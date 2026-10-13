package com.proactivedevs.lessoner.ktlint

import com.pinterest.ktlint.rule.engine.core.api.ElementType
import com.pinterest.ktlint.rule.engine.core.api.Rule
import com.pinterest.ktlint.rule.engine.core.api.RuleId
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtCallableReferenceExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFunction
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtValueArgumentName
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

/**
 * Enforces that dependencies injected through a class' primary constructor (declared as
 * `private val`) are always accessed through an explicit `this.` receiver inside the class body.
 *
 * ktlint is a purely syntactic linter (no type/symbol resolution), so this rule is heuristic:
 * it flags any bare reference whose name matches an injected dependency and that is not already
 * qualified by a receiver. Local declarations / parameters that shadow a dependency name are
 * skipped to avoid false positives.
 */
class RequireThisForInjectedDependenciesRule :
    Rule(
        ruleId = RuleId("$RULE_SET_ID:require-this-injected"),
        about =
            About(
                maintainer = "lessoner",
                repositoryUrl = "https://github.com/reinalx/mic-lessoner",
                issueTrackerUrl = "https://github.com/reinalx/mic-lessoner/issues",
            ),
    ) {
    override fun beforeVisitChildNodes(
        node: ASTNode,
        autoCorrect: Boolean,
        emit: (offset: Int, errorMessage: String, canBeAutoCorrected: Boolean) -> Unit,
    ) {
        if (node.elementType != ElementType.CLASS) return
        val ktClass = node.psi as? KtClass ?: return

        val injectedNames =
            ktClass.primaryConstructor
                ?.valueParameters
                ?.filter { it.hasValOrVar() && it.hasModifier(KtTokens.PRIVATE_KEYWORD) }
                ?.mapNotNull { it.name }
                ?.toSet()
                .orEmpty()
        if (injectedNames.isEmpty()) return

        ktClass
            .collectDescendantsOfType<KtNameReferenceExpression>()
            .filter { it.getReferencedName() in injectedNames }
            .filter { enclosingClassOrObject(it) === ktClass }
            .filter { isImplicitThisAccess(it) }
            .filterNot { isShadowed(it, ktClass) }
            .forEach { reference ->
                emit(
                    reference.node.startOffset,
                    "Injected dependency '${reference.getReferencedName()}' must be accessed via 'this.'",
                    false,
                )
            }
    }

    private fun enclosingClassOrObject(element: KtNameReferenceExpression): KtClassOrObject? =
        PsiTreeUtil.getParentOfType(element, KtClassOrObject::class.java, true)

    private fun isImplicitThisAccess(reference: KtNameReferenceExpression): Boolean {
        // Ignore package / import / type positions.
        if (PsiTreeUtil.getParentOfType(reference, KtImportDirective::class.java, true) != null) return false
        if (PsiTreeUtil.getParentOfType(reference, KtPackageDirective::class.java, true) != null) return false
        if (PsiTreeUtil.getParentOfType(reference, KtTypeReference::class.java, true) != null) return false

        val parent = reference.parent
        // Named argument label: foo(dependency = ...).
        if (parent is KtValueArgumentName) return false
        // Callable reference: ::dependency.
        if (parent is KtCallableReferenceExpression) return false
        // Already qualified by a receiver (this.dependency / other.dependency): it is the selector.
        if (parent is KtQualifiedExpression && parent.selectorExpression === reference) return false
        return true
    }

    private fun isShadowed(
        reference: KtNameReferenceExpression,
        ktClass: KtClass,
    ): Boolean {
        val name = reference.getReferencedName()

        // A parameter of the enclosing function(s)/lambda(s) shadows the dependency.
        var function = PsiTreeUtil.getParentOfType(reference, KtFunction::class.java, true)
        while (function != null && PsiTreeUtil.isAncestor(ktClass, function, false)) {
            if (function.valueParameters.any { it.name == name }) return true
            function = PsiTreeUtil.getParentOfType(function, KtFunction::class.java, true)
        }

        // A local val/var declared before the reference shadows the dependency.
        val scopeRoot = PsiTreeUtil.getParentOfType(reference, KtFunction::class.java, true) ?: return false
        return scopeRoot
            .collectDescendantsOfType<KtProperty>()
            .any { it.isLocal && it.name == name && it.textOffset < reference.textOffset }
    }
}
