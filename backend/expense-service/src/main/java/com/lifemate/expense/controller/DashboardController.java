package com.lifemate.expense.controller;

import com.lifemate.expense.dto.DashboardSummaryDTO;
import com.lifemate.expense.config.RequestHeaders;
import com.lifemate.expense.dto.DashboardSummaryDTO.CategoryBudgetStatus;
import com.lifemate.expense.dto.ExpenseResponseDTO;
import com.lifemate.expense.entity.Account;
import com.lifemate.expense.entity.Category;
import com.lifemate.expense.repository.AccountRepository;
import com.lifemate.expense.repository.CategoryRepository;
import com.lifemate.expense.repository.TransactionRepository;
import com.lifemate.expense.repository.UserProfileRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
@Tag(name = "Dashboard", description = "Read account totals, spending, budgets, and recent transactions.")
public class DashboardController {

    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final UserProfileRepository userProfileRepository;

    @GetMapping("/summary")
    @Operation(summary = "Get the authenticated user's dashboard summary")
    public DashboardSummaryDTO getDashboardSummary(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String userId) {
        BigDecimal totalBalance = accountRepository.findAllByUserIdOrderByAccountNameAsc(userId).stream()
                .map(Account::getBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        LocalDateTime startOfMonth = YearMonth.now().atDay(1).atStartOfDay();
        List<Category> categories = categoryRepository.findAllByUserIdAndActiveTrueOrderByNameAsc(userId);

        List<CategoryBudgetStatus> categoryStatuses = categories.stream().map(cat -> {
            BigDecimal spent = transactionRepository.sumMonthlyExpensesByCategory(
                    cat.getId(), userId, startOfMonth);
            BigDecimal limit = cat.getMonthlyBudgetLimit() != null ? cat.getMonthlyBudgetLimit() : BigDecimal.ZERO;

            double pct = 0.0;
            if (limit.compareTo(BigDecimal.ZERO) > 0) {
                pct = spent.divide(limit, 4, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100))
                        .doubleValue();
            }

            return CategoryBudgetStatus.builder()
                    .categoryId(cat.getId())
                    .categoryName(cat.getName())
                    .monthlyLimit(limit)
                    .spent(spent)
                    .percentageUsed(Math.round(pct * 10.0) / 10.0)
                    .exceeded(limit.compareTo(BigDecimal.ZERO) > 0 && spent.compareTo(limit) > 0)
                    .build();
        }).toList();

        BigDecimal totalSpent = transactionRepository.sumMonthlyExpensesByUser(userId, startOfMonth);

        BigDecimal monthlyIncome = userProfileRepository.findById(userId)
                .map(profile -> profile.getMonthlyIncome())
                .orElse(null);
        BigDecimal availableBalance = monthlyIncome == null
                ? null
                : monthlyIncome.subtract(totalSpent);

        List<ExpenseResponseDTO> recent = transactionRepository
                .findAllByAccount_UserIdOrderByCreatedAtDesc(userId)
                .stream()
                .limit(15)
                .map(tx -> ExpenseResponseDTO.builder()
                        .id(tx.getId())
                        .accountId(tx.getAccount().getId())
                        .accountName(tx.getAccount().getAccountName())
                        .categoryId(tx.getCategory().getId())
                        .categoryName(tx.getCategory().getName())
                        .amount(tx.getAmount())
                        .transactionType(tx.getTransactionType())
                        .merchant(tx.getMerchant())
                        .rawInput(tx.getRawInput())
                        .createdAt(tx.getCreatedAt())
                        .build())
                .toList();

        return DashboardSummaryDTO.builder()
                .totalBalance(totalBalance)
                .monthlyIncome(monthlyIncome)
                .availableBalance(availableBalance)
                .totalMonthlySpent(totalSpent)
                .categoryBudgets(categoryStatuses)
                .recentTransactions(recent)
                .build();
    }
}
