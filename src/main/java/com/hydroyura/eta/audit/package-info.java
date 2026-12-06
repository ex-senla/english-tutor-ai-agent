/**
 * Audit bounded context.
 * <p>
 * Append-only journal of sensitive admin write-actions with real-actor attribution.
 */
@org.springframework.modulith.ApplicationModule(
        allowedDependencies = {"shared :: shared",
                "teacher :: teacher"}
)
package com.hydroyura.eta.audit;
