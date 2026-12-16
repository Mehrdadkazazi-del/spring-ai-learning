# Lesson 05 · Exercises and interview questions

Work in the local lab unless an exercise names the fake-provider tests.

1. Add a record for a glossary entry and add it to the allowlist. Inspect its generated schema. Add an enum property and compare the schema before and after.
2. Compare the `CONCEPT`, `MAP`, and `LIST` formats. Submit a JSON array to the list converter and inspect each returned string.
3. Construct a `NESTED` payload with an example input and output. Try an empty input, an array in place of the POJO and a missing example. Record the first stage that detects each issue.
4. Debug `List<ConceptExplanation>` conversion, then use a raw `List.class` experiment in a test. Compare the element runtime types.
5. Find three ways to pass bean conversion while failing one of the later stages. Try an unknown field, a whitespace-only summary and a contradictory clarification.
6. Debug the comparison test. Inspect the two outgoing JSON requests, identify the settings they share and trace the format difference back to Spring AI.
7. Add a valid domain invariant, such as rejecting duplicate requested metrics. Pick a safe path and code, and write cases to show which stage catches the violation.
8. Add a Persian question to the dataset and write a synthetic result plus expected stage outcomes. Try a question with an ambiguous calendar period.
9. Submit a grounded answer citing the correct withdrawal fixture with a deliberately incorrect amount. Compare the report with the actual fixture and design a focused check using a known fixture value.

## Interview questions

1. How do syntactically valid JSON, schema-valid JSON and a Bean-validated Java value differ?
2. When is a map preferable to a record, and what checks do callers inherit?
3. How does a `ParameterizedTypeReference` preserve a generic type through schema generation and Jackson conversion?
4. Which terminal call returns both metadata and a typed entity, and how would you detect an accidental second inference in a test?
5. What can cause provider schema mode to fail before a model runs? How should a caller discover that failure?
6. A response passes every validator and claims an incorrect transaction count. Which parts of the design should change to verify that claim?
7. How would you enforce authorization if a later lesson added an action that consumed an extracted intent?
8. How would you evaluate native enforcement and model accuracy separately without conflating them with deterministic converter tests?
