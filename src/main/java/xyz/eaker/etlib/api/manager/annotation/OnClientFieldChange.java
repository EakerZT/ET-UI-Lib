package xyz.eaker.etlib.api.manager.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a callback method on an {@link xyz.eaker.etlib.api.manager.IETManaged} class to be invoked
 * on the client whenever the specified {@link AutoSync} field(s) receive an updated value.
 *
 * <p>Supported method signatures:
 * <ul>
 *   <li>Parameterless: {@code void onChanged()}</li>
 *   <li>Old/New pair: {@code void onChanged(T oldVal, T newVal)}</li>
 * </ul>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnClientFieldChange {
    /**
     * One or more {@link AutoSync} Java field names to observe.
     */
    String[] value();
}
