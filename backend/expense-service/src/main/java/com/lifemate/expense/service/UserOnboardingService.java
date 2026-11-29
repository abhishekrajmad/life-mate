package com.lifemate.expense.service;

import com.lifemate.expense.dto.CategoryPlanRequestDTO;
import com.lifemate.expense.dto.CategoryPlanResponseDTO;
import com.lifemate.expense.dto.PlanningSettingsResponseDTO;
import com.lifemate.expense.dto.PlanningSettingsUpdateDTO;
import com.lifemate.expense.entity.Account;
import com.lifemate.expense.entity.Category;
import com.lifemate.expense.entity.UserProfile;
import com.lifemate.expense.exception.ResourceConflictException;
import com.lifemate.expense.exception.ResourceNotFoundException;
import com.lifemate.expense.repository.AccountRepository;
import com.lifemate.expense.repository.CategoryRepository;
import com.lifemate.expense.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserOnboardingService {

    private static final List<DefaultCategory> DEFAULT_CATEGORIES = List.of(
            new DefaultCategory("Food & Dining", "8000.00"),
            new DefaultCategory("Groceries", "6000.00"),
            new DefaultCategory("Transport", "4000.00"),
            new DefaultCategory("Utilities & Bills", "5000.00"),
            new DefaultCategory("Shopping", "7000.00"),
            new DefaultCategory("Entertainment", "3000.00"),
            new DefaultCategory("Health & Fitness", "4000.00"),
            new DefaultCategory("Other", "3000.00"));
    private static final Set<String> SUGGESTED_CATEGORY_NAMES = DEFAULT_CATEGORIES.stream()
            .map(DefaultCategory::name)
            .map(name -> name.toLowerCase(Locale.ROOT))
            .collect(Collectors.toUnmodifiableSet());

    private final UserProfileRepository userProfileRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;

    @Transactional
    public void bootstrap(String authenticatedUserId) {
        String userId = normalizeUserId(authenticatedUserId);
        userProfileRepository.insertIfMissing(userId);
        userProfileRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException("Could not lock user profile for setup"));

        if (accountRepository.findFirstByUserIdOrderByIdAsc(userId).isEmpty()) {
            accountRepository.save(Account.builder()
                    .userId(userId)
                    .accountName("Primary Account")
                    .balance(BigDecimal.ZERO)
                    .currency("INR")
                    .build());
        }

        for (DefaultCategory defaults : DEFAULT_CATEGORIES) {
            if (categoryRepository.findByUserIdAndNameIgnoreCase(userId, defaults.name()).isEmpty()) {
                categoryRepository.save(Category.builder()
                        .userId(userId)
                        .name(defaults.name())
                        .monthlyBudgetLimit(new BigDecimal(defaults.monthlyBudgetLimit()))
                        .build());
            }
        }
    }

    @Transactional
    public PlanningSettingsResponseDTO getSettings(String authenticatedUserId) {
        String userId = normalizeUserId(authenticatedUserId);
        userProfileRepository.insertIfMissing(userId);
        UserProfile profile = userProfileRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Could not load user profile"));
        return toSettingsResponse(profile, categoryRepository.findAllByUserIdOrderByNameAsc(userId));
    }

    @Transactional
    public PlanningSettingsResponseDTO updateSettings(
            String authenticatedUserId, PlanningSettingsUpdateDTO request) {
        String userId = normalizeUserId(authenticatedUserId);
        userProfileRepository.insertIfMissing(userId);
        UserProfile profile = userProfileRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException("Could not lock user profile for settings"));
        Set<Long> existingCategoryIds = categoryRepository.findAllByUserIdOrderByNameAsc(userId).stream()
                .map(Category::getId)
                .collect(Collectors.toSet());

        Set<String> names = new HashSet<>();
        Set<Long> categoryIds = new HashSet<>();
        long activeCategories = request.getCategories().stream()
                .filter(category -> Boolean.TRUE.equals(category.getActive()))
                .count();
        if (activeCategories == 0) {
            throw new IllegalArgumentException("At least one category must remain active");
        }

        for (CategoryPlanRequestDTO categoryRequest : request.getCategories()) {
            String name = categoryRequest.getName().trim();
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                throw new ResourceConflictException("Category names must be unique");
            }
            if (categoryRequest.getId() != null && !categoryIds.add(categoryRequest.getId())) {
                throw new ResourceConflictException("A category can only be updated once per request");
            }

            Category category;
            if (categoryRequest.getId() == null) {
                if (categoryRepository.countByUserId(userId) >= 100) {
                    throw new ResourceConflictException("A user can have at most 100 categories");
                }
                if (categoryRepository.findByUserIdAndNameIgnoreCase(userId, name).isPresent()) {
                    throw new ResourceConflictException("Category name already exists: " + name);
                }
                category = Category.builder().userId(userId).build();
            } else {
                category = categoryRepository.findByIdAndUserId(categoryRequest.getId(), userId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Category not found with ID: " + categoryRequest.getId()));
                categoryRepository.findByUserIdAndNameIgnoreCase(userId, name)
                        .filter(existing -> !existing.getId().equals(category.getId()))
                        .ifPresent(existing -> {
                            throw new ResourceConflictException("Category name already exists: " + name);
                        });
            }

            category.setName(name);
            category.setMonthlyBudgetLimit(categoryRequest.getMonthlyBudgetLimit());
            category.setActive(Boolean.TRUE.equals(categoryRequest.getActive()));
            categoryRepository.save(category);
        }
        if (!categoryIds.equals(existingCategoryIds)) {
            throw new IllegalArgumentException("All existing categories must be included in the settings update");
        }

        profile.setMonthlyIncome(request.getMonthlyIncome());
        profile.setPlanningSetupComplete(true);
        userProfileRepository.save(profile);

        return toSettingsResponse(
                profile, categoryRepository.findAllByUserIdOrderByNameAsc(userId));
    }

    @Transactional
    public void skipSettings(String authenticatedUserId) {
        String userId = normalizeUserId(authenticatedUserId);
        userProfileRepository.insertIfMissing(userId);
        UserProfile profile = userProfileRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException("Could not lock user profile for settings"));
        profile.setPlanningSetupComplete(true);
        userProfileRepository.save(profile);
    }

    private PlanningSettingsResponseDTO toSettingsResponse(UserProfile profile, List<Category> categories) {
        return PlanningSettingsResponseDTO.builder()
                .monthlyIncome(profile.getMonthlyIncome())
                .setupCompleted(profile.isPlanningSetupComplete())
                .categories(categories.stream()
                        .map(category -> CategoryPlanResponseDTO.builder()
                                .id(category.getId())
                                .name(category.getName())
                                .monthlyBudgetLimit(category.getMonthlyBudgetLimit() == null
                                        ? BigDecimal.ZERO : category.getMonthlyBudgetLimit())
                                .active(category.isActive())
                                .suggested(SUGGESTED_CATEGORY_NAMES.contains(
                                        category.getName().toLowerCase(Locale.ROOT)))
                                .build())
                        .toList())
                .build();
    }

    private String normalizeUserId(String userId) {
        if (userId == null || userId.isBlank() || userId.length() > 128) {
            throw new IllegalArgumentException("Authenticated user ID must contain between 1 and 128 characters");
        }
        return userId.trim();
    }

    private record DefaultCategory(String name, String monthlyBudgetLimit) {
    }
}
