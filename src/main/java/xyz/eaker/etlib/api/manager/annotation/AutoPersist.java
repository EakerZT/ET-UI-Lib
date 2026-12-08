package xyz.eaker.etlib.api.manager.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field on an {@link xyz.eaker.etlib.api.manager.IETManaged} class for automatic
 * {@code ValueOutput} / {@code ValueInput} persistence.
 *
 * <p>If {@link #value()} is omitted or empty, the Java field name is used as the serialized key.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface AutoPersist {
    String value() default "";
}
