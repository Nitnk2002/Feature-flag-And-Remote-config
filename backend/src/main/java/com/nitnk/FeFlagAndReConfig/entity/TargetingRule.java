package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.MatchType;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class TargetingRule {
    private String id;

    /**
     * Multi-condition targeting rule combined using matchType (ALL = AND, ANY = OR).
     */
    @Valid
    private List<TargetingCondition> conditions;

    private MatchType matchType = MatchType.ALL;

    /**
     * Legacy single-condition fields retained for backwards compatibility when conditions is empty.
     */
    private String attribute;
    private String operator;
    private Object value;

    /**
     * Value served when the rule matches (defaults to true for boolean flags).
     */
    private Object serve;
}
