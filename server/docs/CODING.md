# Rules
All operations except basic CRUD must be encapsulated by a service object. Minimize number of service objects per feature, group semantically.

REST API structures and runtime data structures must use DAOs instead of custom copies whenever possible.

Minimize dependencies between features. Use only public feature APIs from the base package, DAO structures are permitted. Do not use controllers or service implementations directly: extract the public contract, and verify with developer.

Reuse data structures. Assess an existing structure's fit even though some data not applicable for the new task may be filled with defaults. Assess possible inheritance or refactor to reuse data types. Report changes needed in existing structures for review.  

# Documentation

All public API and data structures must be documented (javadoc); be concise: The overview mentions purpose, links to service or endpoint that uses the type. Methods must specify error conditions and document exceptions thrown, execpt of generic DB, security, ... exceptions thrown by infrastructure. 
First javadoc sentence must contain concise functional summary.

Controller methods must document thrown exceptions or HTTP status codes used. Annotate controller operations and HTTP exception handlers with OpenAPI response annotations for successful responses and known, actionable errors, including applicable bodies and headers. Prefer shared class-level or composed `@ApiResponses` annotations, or accurate advice-derived responses, for common errors; declare operation-specific outcomes explicitly. Apply shared responses only where relevant. These annotations complement Javadocs; generated OpenAPI must reflect actual runtime behavior.

# Testing
Tests must be written for
- controller method: both success and error paths
- service method
- for a use-case, a sequence of method calls that realizes it
- test both service-level, and rest (controller)-level

# Generating code
- Prefer fluent APIs. Avoid fluent/functional conditionals except default/fallbacks, use traditional if instead
- Wheb changing/fixing existing code, minimize the changes. Prefer readability, then change length.
- Do not refactor existing code unless explicitly required.
- Report any code smells. Offer to record into BACKLOG.md, if unrelated to current task.
- Declare null-ability by @Mark