# ADR 0005: Arabic register and terminology (decision B3)

- Status: Accepted by product owner (2026-12-16). Terms need native-speaker review in both markets before beta.
- PRD: FR-010, §10 Localization, NFR-04, Appendix A (Arabic RTL and currency formatting)

## Decision

- **Register:** simple Modern Standard Arabic, one `ar` base locale. Small `ar-EG` and `ar-SA` overrides only where financial terms differ.
- **Gender-neutral copy:** use noun and verbal-noun forms («إضافة معاملة», «حفظ») rather than gendered imperatives («أضف» / «أضيفي»).
- **Digits:** Latin digits for amounts by default, with a user setting later. Unvalidated; confirm in research.
- **User-entered names** (accounts, categories, payees) are stored and shown as typed. A language switch never translates or changes them.

## Glossary (initial)

| English | Arabic | Note |
|---|---|---|
| Budget / plan | ميزانية / الخطة | |
| Available to assign | متاح للتوزيع | |
| Assigned | المخصص | |
| Activity | الحركة | |
| Available | المتاح | |
| Account | حساب | |
| Cash | نقدي | |
| Bank | بنك | |
| Wallet | محفظة | e.g. mobile wallets |
| Income | دخل | |
| Expense | مصروف | |
| Salary | راتب | Egypt also uses مرتب |
| Installment | قسط / أقساط | |
| Credit card | بطاقة ائتمان | |
| Own-account transfer | تحويل | |
| Remittance to another person | حوالة | Confirm with Egyptian users |
| Opening balance | الرصيد الافتتاحي | |
| Reconcile (balance) | مطابقة الرصيد | Slice 3; confirm with users in both markets |
| Balance adjustment | تسوية الرصيد | Never shown as income or spending |
| Zakah, nisab, hawl | زكاة، النصاب، الحول | |
| EGP | ج.م | ISO code fallback |
| SAR | ر.س | The 2025 riyal symbol has limited font support; verify before use |
| USD | دولار | |
