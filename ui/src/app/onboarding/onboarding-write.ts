import { HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable, Injector } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';
import { planChanges, toLimits, toPlan } from '../settings/ai/plan-draft';
import { cvRecipient, onboardingPlan } from './onboarding-ai';
import { browserZone } from './sites-step';
import { covers } from './country-presets';
import { OnboardingAnswers } from './onboarding-answers';
import { OnboardingNotice } from './onboarding-notice';
import { onboardingRequest, pageOfPart } from './onboarding-request';
import { WriteRefusal } from './summary-step';

/** A server's reason may come without a period, and another sentence follows it. */
function sentence(text: string): string {
  return /[.!?…]$/.test(text) ? text : `${text}.`;
}

/**
 * The end of Onboarding: one `POST /api/onboarding`, then the plan of the AI tasks and the CV, which need the settings. What
 * fails after the settings are written no longer stops Onboarding: Digest says it.
 */
@Injectable()
export class OnboardingWrite {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  private readonly answers = inject(OnboardingAnswers);
  private readonly notice = inject(OnboardingNotice);
  private readonly injector = inject(Injector);

  /**
   * `null` once the settings are written; the refusal otherwise. `cvShown` is the provider page 10 named as getting
   * the CV, `null` when it named none.
   */
  async write(cvShown: string | null): Promise<WriteRefusal | null> {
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
    const planned = await this.savePlan();
    // The strip read the pipeline before there was a plan: its play button would stay wrong until the next poll.
    void this.injector.get(PipelineStore).readAgain();
    if (planned) await this.uploadCv(planned.reviewer, cvShown);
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

  /**
   * Stores who does Evaluate and Prepare and with which models. The limits have no page here and go back as stored.
   * Returns who reviews the CV under that plan; `null` when nothing could be stored: the CV then stays, as the old plan
   * must not decide who reads it.
   */
  private async savePlan(): Promise<{ reviewer: string | null } | null> {
    try {
      const [stored, options] = await Promise.all([
        this.api.readModelPlan(),
        this.api.readModelOptions(),
      ]);
      const draft = onboardingPlan(options, stored, this.answers.snapshot());
      const limits = toLimits(stored);
      if (planChanges(stored, draft, limits) > 0) {
        await this.api.saveModelPlan(toPlan(draft, limits, stored.version));
      }
      const answers = this.answers.snapshot();
      return { reviewer: cvRecipient(options, stored, answers)?.name ?? null };
    } catch (error) {
      const words = this.i18n.t();
      const file = this.answers.cv() === 'file' && this.answers.cvFile() !== null;
      const reason = sentence(problemMessage(error, words.problem));
      this.notice.say(words.onboarding.finish.planFailed(reason, file), { toAiSettings: true });
      return null;
    }
  }

  /** A CV that would be sent for review goes only to the provider the user was told of. */
  private async uploadCv(reviewer: string | null, shown: string | null): Promise<void> {
    const file = this.answers.cv() === 'file' ? this.answers.cvFile() : null;
    if (!file) return;
    if (reviewer !== null && reviewer !== shown) {
      this.notice.say(this.i18n.t().onboarding.finish.cvNotShown(reviewer));
      return;
    }
    try {
      await this.api.uploadCv(file, null);
    } catch (error) {
      const words = this.i18n.t();
      const reason = sentence(problemMessage(error, words.problem));
      this.notice.say(words.onboarding.finish.cvFailed(reason));
    }
  }
}
