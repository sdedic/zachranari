All operations except basic CRUD must be encapsulated by a service object. Minimize number of service objects per feature, group semantically.

REST API structures and runtime data structures must use DAOs instead of custom copies whenever possible.

Minimize dependencies between features. Use only public feature APIs from the base package, DAO structures are permitted. Do not use controllers or service implementations directly: extract the public contract, and verify with developer.

All public API and data structures must be documented (javadoc); be concise: The overview mentions purpose, links to service or endpoint that uses the type. Methods must specify error conditions and document exceptions thrown, execpt of generic DB, security, ... exceptions thrown by infrastructure.

Controller methods must document thrown exceptions or http status codes used. OpenApi YAML must document both success and error codes.

Tests must be written for
- controller method: both success and error paths
- service method
- for a use-case, a sequence of method calls that realizes it
- test both service-level, and rest (controller)-level

