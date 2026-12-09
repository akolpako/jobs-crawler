import { HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { I18n } from '../i18n/i18n';
import { browserZone } from './sites-step';
import { covers } from './country-presets';
import { OnboardingAnswers } from './onboarding-answers';
import { OnboardingNotice } from './onboarding-notice';
import { onboardingRequest, pageOfPart } from './onboarding-request';
import { WriteRefusal } from './summary-step';

/**
 * The end of Onboarding: one `POST /api/onboarding`, then the AI settings and the CV, which need the settings. What
 * fails after the settings are written no longer stops Onboarding: Digest says it.
 */
@Injectable()
export class OnboardingWrite {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  private readonly answers = inject(OnboardingAnswers);
  private readonly notice = inject(OnboardingNotice);

  /** `null` once the settings are written; the refusal otherwise. */
  async write(): Promise<WriteRefusal | null> {
    try {
      const countries = this.answers.countries();
      const sources = (await this.api.readSources())
        .filter((s) => s.adapter && covers(s, countries))
        .map((s) => s.id);
      await this.api.onboard(onboardingRequest(this.parts(sources), this.i18n.t().onboarding));
    } catch (error) {
      return this.refusal(error);
    }
    this.notice.dismiss();
    await this.saveModel();
    await this.uploadCv();
    return null;
  }

  private parts(sources: readonly string[]) {
    const a = this.answers;
    return {
      language: this.i18n.language(),
      zone: browserZone(),
      countries: a.countries(),
      currencies: a.merged().currencies,
      scope: a.ruleScope(),
      keywords: a.keywords(),
      pass: a.pass(),
      fail: a.fail(),
      rules: a.rules(),
      points: a.points(),
      tech: a.tech(),
      notes: a.notes(),
      sources,
      sites: a.sites().filter((id) => sources.includes(id)),
      schedule: a.schedule(),
    };
  }

  private refusal(error: unknown): WriteRefusal {
    if (error instanceof HttpErrorResponse && error.status === 409) return { kind: 'conflict' };
    const part: unknown = error instanceof HttpErrorResponse ? error.error?.part : undefined;
    return {
      kind: 'part',
      text: problemMessage(error, this.i18n.t().problem),
      page: pageOfPart(part),
    };
  }

  /** The tier and the CV advice, only when they differ from what the server keeps. */
  private async saveModel(): Promise<void> {
    if (this.answers.mode() !== 'builtin') return;
    const tier = this.answers.tier();
    const advice = this.answers.cv() === 'file' ? this.answers.cvAdvice() : null;
    if (tier === null && advice === null) return;
    try {
      const stored = await this.api.readModelSettings();
      const next = { ...stored, tier: tier ?? stored.tier, cvAdvice: advice ?? stored.cvAdvice };
      if (next.tier === stored.tier && next.cvAdvice === stored.cvAdvice) return;
      await this.api.saveModelSettings(next);
    } catch (error) {
      this.notice.say(problemMessage(error, this.i18n.t().problem));
    }
  }

  private async uploadCv(): Promise<void> {
    const file = this.answers.cv() === 'file' ? this.answers.cvFile() : null;
    if (!file) return;
    try {
      await this.api.uploadCv(file, null);
    } catch (error) {
      const words = this.i18n.t();
      this.notice.say(words.onboarding.finish.cvFailed(problemMessage(error, words.problem)));
    }
  }
}
