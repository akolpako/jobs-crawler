# Translation

The user reads the vacancies in `language`, the main language. Translate every rated vacancy, not the rejected ones. A vacancy that has `translation` keeps it, whatever its `targetLanguage`: do not translate it again. For every other vacancy, decide the language of its `text`:

- Not in `language`: give `sourceLanguage` as the ISO 639-1 code of the text (`de`, `en`, `fr`, `it`), `targetLanguage` set to `language` and `text`, the whole text in `language`. Translate, do not summarise, shorten, explain or add: every paragraph stays one line, every list item stays a line starting with `- `, in the same order. Keep names of companies, products and technologies, numbers, salaries and percentages as they are. A text mostly in one language with a few lines in another is in the first.
- Already in `language`: give `sourceLanguage` and `targetLanguage` both set to `language` and no `text`, so the vacancy is not handed out for translation again.

One translation per vacancy, after its rating. The translation never changes the rating, quotes or summary: they come from the original.
