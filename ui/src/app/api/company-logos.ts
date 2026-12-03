import { computed, inject, Service, signal } from '@angular/core';
import { logoAddress } from './company';
import { JobsApi } from './jobs-api';

/**
 * Which companies have a logo, read once when the shell starts, so that a screen asks only for logos there are and
 * shows the initials of the others. Until the answer, and when it fails, every company shows its initials.
 */
@Service()
export class CompanyLogos {
  private readonly asked = signal(false);
  private readonly resource = inject(JobsApi).companyLogos(() => this.asked());
  private readonly ids = computed(
    () => new Set(this.resource.hasValue() ? this.resource.value() : []),
  );

  /** Reads the companies with a logo; again when called after the first time. */
  load(): void {
    if (this.asked()) {
      this.resource.reload();
      return;
    }
    this.asked.set(true);
  }

  /** The address of the company's logo; `null` for the initials. */
  logo(companyId: string | null): string | null {
    return companyId !== null && this.ids().has(companyId) ? logoAddress(companyId) : null;
  }
}
