package com.lifemate.expense.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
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
public class PlanningSettingsUpdateDTO {

    @DecimalMin(value = "0.00", message = "Monthly income must not be negative")
    @Digits(integer = 10, fraction = 2,
            message = "Monthly income must fit 10 integer and 2 decimal digits")
    private BigDecimal monthlyIncome;

    @NotEmpty(message = "At least one category must be provided")
    @Size(max = 100, message = "At most 100 categories can be configured")
    private List<@Valid CategoryPlanRequestDTO> categories;
}
