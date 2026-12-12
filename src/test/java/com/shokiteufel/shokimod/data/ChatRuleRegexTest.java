package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An invalid regex of a chat rule is compiled only once (the failure is remembered), and a change of the pattern or of the
 * case sensitivity is still detected. Before, every call - every chat line - compiled the invalid pattern anew.
 */
class ChatRuleRegexTest {

    @Test
    void anInvalidPatternStaysInvalidOnEveryCall() {
        ChatRule rule = new ChatRule();
        rule.regex = true;
        rule.filter = "(";
        assertFalse(rule.filterIsValid());
        assertFalse(rule.filterIsValid());
        assertFalse(rule.filterIsValid());
    }

    @Test
    void aChangedPatternIsPickedUpAfterAFailure() {
        ChatRule rule = new ChatRule();
        rule.regex = true;
        rule.filter = "(";
        assertFalse(rule.filterIsValid());
        rule.filter = "drop (\\d+)";
        assertTrue(rule.filterIsValid(), "a new, valid pattern applies immediately");
        rule.filter = "[";
        assertFalse(rule.filterIsValid(), "and a new invalid one likewise");
    }

    @Test
    void theExceptionPatternIsHandledTheSameWay() {
        ChatRule rule = new ChatRule();
        rule.regex = true;
        rule.except = "(";
        assertFalse(rule.exceptIsValid());
        assertFalse(rule.exceptIsValid());
        rule.except = "ok";
        assertTrue(rule.exceptIsValid());
    }

    @Test
    void aValidPatternIsStillValidAfterCalls() {
        ChatRule rule = new ChatRule();
        rule.regex = true;
        rule.filter = "a+b";
        assertTrue(rule.filterIsValid());
        assertTrue(rule.filterIsValid());
    }
}
