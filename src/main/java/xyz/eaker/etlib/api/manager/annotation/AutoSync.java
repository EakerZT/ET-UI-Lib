package xyz.eaker.etlib.api.manager.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field on an {@link xyz.eaker.etlib.api.manager.IETManaged} object for automatic
 * server-to-client network synchronization (initial chunk load + manual {@code markSyncDirty} deltas).
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface AutoSync {
}
