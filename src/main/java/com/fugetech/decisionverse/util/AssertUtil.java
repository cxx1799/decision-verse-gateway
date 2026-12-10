package com.fugetech.decisionverse.util;

import com.fugetech.decisionverse.exception.BizException;

import java.util.function.Supplier;

public final class AssertUtil {

    private AssertUtil() {
    }

    public static <X extends Throwable> void isTrue(boolean expression, Supplier<? extends X> supplier) throws X {
        if (!expression) {
            throw supplier.get();
        }
    }

    public static void isTrue(boolean expression, String errorMsgTemplate, Object... params) {
        isTrue(expression, () -> new BizException(String.format(errorMsgTemplate, params)));
    }

    public static <X extends Throwable> void isFalse(boolean expression, Supplier<X> errorSupplier) throws X {
        if (expression) {
            throw errorSupplier.get();
        }
    }

    public static void isFalse(boolean expression, String errorMsgTemplate, Object... params) {
        isFalse(expression, () -> new BizException(String.format(errorMsgTemplate, params)));
    }

    public static void notNull(Object obj, String message) {
        isTrue(obj != null, message);
    }
}
