package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.TargetingOperator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class TargetingCondition {
    @NotBlank(message = "Condition attribute is required")
    private String attribute;

    @NotNull(message = "Condition operator is required")
    private TargetingOperator operator;

    /**
     * Expected comparison value (String, Number, Boolean, or List for IN / NOT_IN).
     * Optional for EXISTS / NOT_EXISTS.
     */
    private Object value;
}
