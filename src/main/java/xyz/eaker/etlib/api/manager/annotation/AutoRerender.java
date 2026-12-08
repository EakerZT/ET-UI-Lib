package xyz.eaker.etlib.api.manager.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Used alongside {@link AutoSync}: instructs the client to call
 * {@link xyz.eaker.etlib.api.manager.IETManaged#scheduleRenderUpdate()} whenever this field's
 * synchronized value changes on the client.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface AutoRerender {
}
