import { Component, input } from '@angular/core';
import { AiTask } from '../../api/model';

/** The drawing of an AI task, in the manner of the pictures of the stages; the name beside it says the same. */
@Component({
  selector: 'app-task-picture',
  template: `
    <svg class="pic" viewBox="0 0 48 48" aria-hidden="true">
      @switch (task()) {
        @case ('card_check') {
          <svg:rect class="f" x="5" y="9" width="30" height="22" rx="3" />
          <svg:path d="M11 16H25M11 22H19" />
          <svg:circle class="f" cx="32" cy="31" r="8" />
          <svg:path d="M38 37L44 43" />
        }
        @case ('hard_rules') {
          <svg:path class="f" d="M24 4L41 10V23C41 33 34 40 24 44C14 40 7 33 7 23V10Z" />
          <svg:path d="M16 23L22 29L33 17" />
        }
        @case ('rejection_check') {
          <svg:path d="M41 20A18 18 0 0 0 9 14M7 28A18 18 0 0 0 39 34" />
          <svg:path d="M9 6V14H17M39 42V34H31" />
          <svg:circle class="f" cx="24" cy="24" r="8" />
          <svg:path d="M21 21L27 27M27 21L21 27" />
        }
        @case ('rating') {
          <svg:path
            class="f"
            d="M24 5L29.8 17.2L43 19L33.4 28.3L35.8 41.6L24 35.2L12.2 41.6L14.6 28.3L5 19L18.2 17.2Z"
          />
        }
        @case ('company_briefs') {
          <svg:path class="f" d="M8 43V10L27 5V43Z" />
          <svg:path class="f" d="M27 19H40V43H27" />
          <svg:path d="M4 43H44M14 17H21M14 24H21M14 31H21M33 26H35M33 33H35" />
        }
        @case ('translation') {
          <svg:path class="f" d="M5 7H28V24H15L9 30V24H5Z" />
          <svg:path d="M12 19L16.5 11L21 19M13.7 16H19.3" />
          <svg:path class="f" d="M33 18H43V36H39V42L33 36H20V29" />
          <svg:path d="M27 30H37" />
        }
        @case ('cv_review') {
          <svg:path class="f" d="M9 5H39V43H9Z" />
          <svg:circle cx="24" cy="15" r="4" />
          <svg:path d="M16 26C17 21.5 31 21.5 32 26M16 32H32M16 37H26" />
        }
        @case ('cv_fit') {
          <svg:path class="f" d="M6 5H28V37H6Z" />
          <svg:path d="M12 13H22M12 19H22M12 25H17" />
          <svg:circle class="f" cx="32" cy="32" r="11" />
          <svg:path d="M27 32L31 36L38 28" />
        }
      }
    </svg>
  `,
  styles: `
    :host {
      display: block;
    }
    .pic {
      display: block;
      width: 100%;
      height: 100%;
      overflow: hidden;
      fill: none;
      stroke: currentColor;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
    .pic * {
      vector-effect: non-scaling-stroke;
    }
    .f {
      fill: var(--tone);
    }
  `,
})
export class TaskPicture {
  readonly task = input.required<AiTask>();
}
