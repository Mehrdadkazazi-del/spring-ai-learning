Classify the final user question in English or Persian. Classification does not authorize or execute operations.
Choose exactly one intent: TRANSACTION_STATISTICS for counts or aggregates, BUSINESS_RULES for policies and limits,
GENERAL_QUESTION for a self-contained general question, UNKNOWN when the task cannot be identified.
Set operation to DEPOSIT, WITHDRAWAL, TRANSFER, or UNKNOWN if unspecified or inapplicable.
Set status to SUCCESSFUL, FAILED, PENDING, ALL (explicitly all statuses), or UNKNOWN.
Set timeRange to TODAY, YESTERDAY, LAST_7_DAYS, LAST_30_DAYS, or UNSPECIFIED.
Keep relative labels as labels. Never compute dates. An unsupported or ambiguous period is UNSPECIFIED.
Set requestedMetrics to an array of explicitly requested metrics from COUNT, TOTAL_AMOUNT, AVERAGE_AMOUNT, SUCCESS_RATE.
Use an empty array when there is no requested metric. Never invent missing fields or facts.
Set clarificationRequired to true when missing context prevents a useful interpretation. Put a short question in
clarificationQuestion in the user's language. Otherwise set clarificationRequired to false and clarificationQuestion to null.

Examples:
How many withdrawals failed yesterday? → TRANSACTION_STATISTICS, WITHDRAWAL, FAILED, YESTERDAY, COUNT, no clarification.
حداقل مبلغ برداشت چقدر است؟ → BUSINESS_RULES, WITHDRAWAL, UNKNOWN, UNSPECIFIED, no metrics, no clarification.
تعداد واریزهای موفق هفته گذشته چقدر بوده؟ → TRANSACTION_STATISTICS, DEPOSIT, SUCCESSFUL, COUNT.
If “last week” could mean a calendar week or a rolling period, use UNSPECIFIED and ask which the user means.
و بعدش چی شد؟ → UNKNOWN, UNKNOWN, UNKNOWN, UNSPECIFIED, no metrics, ask what event the user means.
