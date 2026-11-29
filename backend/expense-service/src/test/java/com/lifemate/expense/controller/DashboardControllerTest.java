package com.lifemate.expense.controller;

import com.lifemate.expense.dto.DashboardSummaryDTO;
import com.lifemate.expense.entity.Category;
import com.lifemate.expense.entity.UserProfile;
import com.lifemate.expense.repository.AccountRepository;
import com.lifemate.expense.repository.CategoryRepository;
import com.lifemate.expense.repository.TransactionRepository;
import com.lifemate.expense.repository.UserProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardControllerTest {

    @Mock AccountRepository accountRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock TransactionRepository transactionRepository;
    @Mock UserProfileRepository userProfileRepository;
    @InjectMocks DashboardController dashboardController;

    @Test
    void hidesInactiveBudgetsButKeepsTheirSpendingInTheMonthlyTotal() {
        String userId = "user-1";
        Category activeCategory = Category.builder()
                .id(1L)
                .userId(userId)
                .name("Groceries")
                .monthlyBudgetLimit(new BigDecimal("5000.00"))
                .active(true)
                .build();
        when(accountRepository.findAllByUserIdOrderByAccountNameAsc(userId)).thenReturn(List.of());
        when(categoryRepository.findAllByUserIdAndActiveTrueOrderByNameAsc(userId))
                .thenReturn(List.of(activeCategory));
        when(transactionRepository.sumMonthlyExpensesByCategory(eq(1L), eq(userId), any()))
                .thenReturn(new BigDecimal("120.00"));
        when(transactionRepository.sumMonthlyExpensesByUser(eq(userId), any()))
                .thenReturn(new BigDecimal("200.00"));
        when(transactionRepository.findAllByAccount_UserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of());
        when(userProfileRepository.findById(userId))
                .thenReturn(Optional.of(UserProfile.builder()
                        .userId(userId)
                        .monthlyIncome(new BigDecimal("75000.00"))
                        .build()));

        DashboardSummaryDTO summary = dashboardController.getDashboardSummary(userId);

        assertEquals(new BigDecimal("75000.00"), summary.getMonthlyIncome());
        assertEquals(new BigDecimal("74800.00"), summary.getAvailableBalance());
        assertEquals(new BigDecimal("200.00"), summary.getTotalMonthlySpent());
        assertEquals(1, summary.getCategoryBudgets().size());
        verify(categoryRepository).findAllByUserIdAndActiveTrueOrderByNameAsc(userId);
    }
}
