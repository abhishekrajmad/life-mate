package com.lifemate.expense.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlanningSettingsResponseDTO {
    private BigDecimal monthlyIncome;
    private boolean setupCompleted;
    private List<CategoryPlanResponseDTO> categories;
}
