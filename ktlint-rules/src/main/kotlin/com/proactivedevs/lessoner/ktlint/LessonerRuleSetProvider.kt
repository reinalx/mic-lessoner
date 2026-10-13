package com.proactivedevs.lessoner.ktlint

import com.pinterest.ktlint.cli.ruleset.core.api.RuleSetProviderV3
import com.pinterest.ktlint.rule.engine.core.api.RuleProvider
import com.pinterest.ktlint.rule.engine.core.api.RuleSetId

internal const val RULE_SET_ID = "lessoner"

/**
 * Registers the custom lessoner ktlint rules so they can be discovered by the ktlint engine
 * (and therefore by Spotless via <customRuleSets>).
 */
class LessonerRuleSetProvider : RuleSetProviderV3(RuleSetId(RULE_SET_ID)) {
    override fun getRuleProviders(): Set<RuleProvider> =
        setOf(
            RuleProvider { RequireThisForInjectedDependenciesRule() },
        )
}
