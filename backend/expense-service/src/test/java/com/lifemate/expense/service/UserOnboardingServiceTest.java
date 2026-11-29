package com.lifemate.expense.service;

import com.lifemate.expense.entity.Account;
import com.lifemate.expense.entity.Category;
import com.lifemate.expense.entity.UserProfile;
import com.lifemate.expense.dto.CategoryPlanRequestDTO;
import com.lifemate.expense.dto.PlanningSettingsUpdateDTO;
import com.lifemate.expense.repository.AccountRepository;
import com.lifemate.expense.repository.CategoryRepository;
import com.lifemate.expense.repository.UserProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserOnboardingServiceTest {

    private static final String USER_ID = "firebase-uid";

    @Mock UserProfileRepository userProfileRepository;
    @Mock AccountRepository accountRepository;
    @Mock CategoryRepository categoryRepository;
    @InjectMocks UserOnboardingService userOnboardingService;

    @Test
    void createsDefaultAccountAndBudgetsForNewVerifiedUser() {
        when(userProfileRepository.findByUserIdForUpdate(USER_ID))
                .thenReturn(Optional.of(UserProfile.builder().userId(USER_ID).build()));
        when(accountRepository.findFirstByUserIdOrderByIdAsc(USER_ID)).thenReturn(Optional.empty());
        when(categoryRepository.findByUserIdAndNameIgnoreCase(eq(USER_ID), anyString()))
                .thenReturn(Optional.empty());

        userOnboardingService.bootstrap(USER_ID);

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(userProfileRepository).insertIfMissing(USER_ID);
        verify(accountRepository).save(accountCaptor.capture());
        assertEquals(USER_ID, accountCaptor.getValue().getUserId());
        assertEquals("Primary Account", accountCaptor.getValue().getAccountName());
        assertEquals(BigDecimal.ZERO, accountCaptor.getValue().getBalance());
        assertEquals("INR", accountCaptor.getValue().getCurrency());

        ArgumentCaptor<Category> categoryCaptor = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository, org.mockito.Mockito.times(8)).save(categoryCaptor.capture());
        assertEquals(8, categoryCaptor.getAllValues().size());
        assertEquals(new BigDecimal("8000.00"), categoryCaptor.getAllValues().stream()
                .filter(category -> category.getName().equals("Food & Dining"))
                .findFirst().orElseThrow().getMonthlyBudgetLimit());
        assertEquals(true, categoryCaptor.getAllValues().stream().allMatch(Category::isActive));
    }

    @Test
    void doesNotDuplicateExistingUserDataOnRetry() {
        when(userProfileRepository.findByUserIdForUpdate(USER_ID))
                .thenReturn(Optional.of(UserProfile.builder().userId(USER_ID).build()));
        when(accountRepository.findFirstByUserIdOrderByIdAsc(USER_ID))
                .thenReturn(Optional.of(Account.builder().id(1L).userId(USER_ID).build()));
        when(categoryRepository.findByUserIdAndNameIgnoreCase(eq(USER_ID), anyString()))
                .thenAnswer(invocation -> Optional.of(Category.builder()
                        .userId(USER_ID)
                        .name(invocation.getArgument(1))
                        .build()));

        userOnboardingService.bootstrap(USER_ID);

        verify(userProfileRepository).insertIfMissing(USER_ID);
        verify(accountRepository, never()).save(any(Account.class));
        verify(categoryRepository, never()).save(any(Category.class));
    }

    @Test
    void rejectsInvalidUserIdBeforeCreatingProfile() {
        assertThrows(IllegalArgumentException.class, () -> userOnboardingService.bootstrap("u".repeat(129)));

        verify(userProfileRepository, never()).insertIfMissing(anyString());
    }

    @Test
    void savesIncomeAndCustomCategoriesWithoutChangingLedgerBalance() {
        UserProfile profile = UserProfile.builder().userId(USER_ID).build();
        Category suggested = Category.builder().id(1L).userId(USER_ID).name("Food & Dining")
                .monthlyBudgetLimit(new BigDecimal("8000.00")).build();
        when(userProfileRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(profile));
        when(categoryRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(suggested));
        when(categoryRepository.findByUserIdAndNameIgnoreCase(USER_ID, "Food & Dining"))
                .thenReturn(Optional.of(suggested));
        when(categoryRepository.findByUserIdAndNameIgnoreCase(USER_ID, "Hiking"))
                .thenReturn(Optional.empty());
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> {
            Category category = invocation.getArgument(0);
            if (category.getId() == null) category.setId(2L);
            return category;
        });
        when(categoryRepository.findAllByUserIdOrderByNameAsc(USER_ID))
                .thenReturn(List.of(suggested), List.of(suggested, Category.builder().id(2L).userId(USER_ID)
                        .name("Hiking").monthlyBudgetLimit(new BigDecimal("1500.00")).active(true).build()));

        var settings = userOnboardingService.updateSettings(USER_ID, PlanningSettingsUpdateDTO.builder()
                .monthlyIncome(new BigDecimal("75000.00"))
                .categories(List.of(
                        CategoryPlanRequestDTO.builder()
                                .id(1L)
                                .name("Food & Dining")
                                .monthlyBudgetLimit(new BigDecimal("8000.00"))
                                .active(false)
                                .build(),
                        CategoryPlanRequestDTO.builder()
                                .name("Hiking")
                                .monthlyBudgetLimit(new BigDecimal("1500.00"))
                                .active(true)
                                .build()))
                .build());

        assertEquals(new BigDecimal("75000.00"), profile.getMonthlyIncome());
        assertEquals(true, profile.isPlanningSetupComplete());
        assertEquals(false, suggested.isActive());
        assertEquals(true, settings.isSetupCompleted());
        assertEquals("Hiking", settings.getCategories().stream()
                .filter(category -> category.getName().equals("Hiking"))
                .findFirst().orElseThrow().getName());
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void skipMarksSetupCompleteWithoutChangingDefaultBudgets() {
        UserProfile profile = UserProfile.builder().userId(USER_ID).build();
        when(userProfileRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(profile));

        userOnboardingService.skipSettings(USER_ID);

        assertEquals(true, profile.isPlanningSetupComplete());
        assertEquals(null, profile.getMonthlyIncome());
        verify(categoryRepository, never()).save(any(Category.class));
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void refusesToSaveAPlanWithoutAnActiveCategory() {
        when(userProfileRepository.findByUserIdForUpdate(USER_ID))
                .thenReturn(Optional.of(UserProfile.builder().userId(USER_ID).build()));

        assertThrows(IllegalArgumentException.class,
                () -> userOnboardingService.updateSettings(USER_ID, PlanningSettingsUpdateDTO.builder()
                        .categories(List.of(CategoryPlanRequestDTO.builder()
                                .id(1L)
                                .name("Food & Dining")
                                .monthlyBudgetLimit(new BigDecimal("8000.00"))
                                .active(false)
                                .build()))
                        .build()));

        verify(categoryRepository, never()).save(any(Category.class));
        verify(userProfileRepository, never()).save(any(UserProfile.class));
    }
}
