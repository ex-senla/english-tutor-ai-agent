/**
 * Support bounded context.
 * <p>
 * Manages teacher support threads and messages.
 */
@org.springframework.modulith.ApplicationModule(
        allowedDependencies = {"shared :: shared",
                "teacher :: teacher",
                "audit :: audit"}
)
package com.hydroyura.eta.support;
