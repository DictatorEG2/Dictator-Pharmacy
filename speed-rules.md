# Speed Rules

Apply these rules to every Dictator application and backend.

1. **Database indexes:** Create indexes for fields used frequently in search, filters, joins, ordering, and pagination. Review query plans when a table grows.
2. **No N+1:** Do not issue one database query or HTTP request per item. Use joins, bulk reads, batched writes, or bounded batch endpoints.
3. **No SELECT *:** Select only the columns the screen or operation needs.
4. **Pagination:** Load large lists in pages of 20 records and provide a clear “عرض المزيد” action. Do not load an entire remote catalogue or history into memory.
5. **Caching:** Cache static/reference data and reuse it; define when it is refreshed or invalidated.

Also:
- Bound page size, request body size, batch size, and download size.
- Keep UI work off the main thread.
- Prefer streaming or page-by-page processing for large sync operations.
- Do not trade correctness, tenant isolation, or transaction safety for speed.
