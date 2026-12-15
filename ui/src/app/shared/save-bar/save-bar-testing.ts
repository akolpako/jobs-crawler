import { TestRequest } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { expect, vi } from 'vitest';
import { expectBusy, expectIdle } from '../../api/write-testing';

export const saveButtonOf = (page: HTMLElement) =>
  page.querySelector<HTMLButtonElement>('app-save-bar button.primary')!;

export const discardButtonOf = (page: HTMLElement) =>
  page.querySelector<HTMLButtonElement>('app-save-bar button:not(.primary)')!;

/**
 * Presses Save twice with the focus on it and checks that one request goes, both buttons of the bar say they are
 * busy and the focus stays on Save. The page is in the document.
 *
 * @param sent reads the one request of the save; it throws on none or a second one.
 */
export async function pressSaveTwice(
  page: HTMLElement,
  sent: () => Promise<TestRequest>,
): Promise<TestRequest> {
  const save = saveButtonOf(page);
  save.focus();
  save.click();
  save.click();
  const request = await sent();
  TestBed.tick();
  expectBusy(save, discardButtonOf(page));
  expect(document.activeElement).toBe(save);
  return request;
}

/** Waits until the bar takes a press again. */
export function expectSaveBarIdle(page: HTMLElement): Promise<void> {
  return vi.waitFor(() => {
    TestBed.tick();
    expectIdle(saveButtonOf(page), discardButtonOf(page));
  });
}

/** After a stale save the focus is on the line of the bar that says so. */
export function expectFocusInSaveBar(page: HTMLElement): void {
  expect(page.querySelector('app-save-bar')!.contains(document.activeElement)).toBe(true);
}
