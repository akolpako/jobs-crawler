import { HttpErrorResponse } from '@angular/common/http';
import { en } from '../i18n/en';
import { ru } from '../i18n/ru';
import { isProblemOfType, NAME_TAKEN, problemMessage } from './problem';

describe('problemMessage', () => {
  function answer(status: number, error: unknown = null): HttpErrorResponse {
    return new HttpErrorResponse({ status, statusText: 'Status', error });
  }

  const PROBLEM = { title: 'Bad Request', status: 400, detail: 'Причина не найдена: bogus.' };

  it('gives the detail of a refusal as the server wrote it', () => {
    expect(problemMessage(answer(400, PROBLEM), en.problem)).toBe('Причина не найдена: bogus.');
  });

  it('gives a sentence of the catalog for a fault of the server, not its English detail', () => {
    const fault = answer(500, { status: 500, detail: 'Internal error, see the server log' });

    expect(problemMessage(fault, en.problem)).toBe('The server failed; its log says why.');
    expect(problemMessage(fault, ru.problem)).toBe('Сбой на сервере; причина в его журнале.');
  });

  it('says the server is not reachable when nothing answered', () => {
    expect(problemMessage(answer(0), ru.problem)).toBe('Сервер недоступен.');
  });

  it('names the status of a refusal without a problem', () => {
    expect(problemMessage(answer(404), en.problem)).toBe('The server answered 404.');
  });

  it('says something went wrong for an error that is not an answer', () => {
    expect(problemMessage(new Error('boom'), ru.problem)).toBe('Что-то пошло не так.');
  });
});

describe('isProblemOfType', () => {
  const conflict = (error: unknown) =>
    new HttpErrorResponse({ status: 409, statusText: 'Conflict', error });

  it('tells a taken name by its type', () => {
    expect(isProblemOfType(conflict({ type: NAME_TAKEN, status: 409 }), NAME_TAKEN)).toBe(true);
  });

  it('does not take a problem of another type or without one for it', () => {
    expect(isProblemOfType(conflict({ type: 'about:blank', status: 409 }), NAME_TAKEN)).toBe(false);
    expect(isProblemOfType(conflict({ status: 409 }), NAME_TAKEN)).toBe(false);
    expect(isProblemOfType(new Error('no answer'), NAME_TAKEN)).toBe(false);
  });
});
