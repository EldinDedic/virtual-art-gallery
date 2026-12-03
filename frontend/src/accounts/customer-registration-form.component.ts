import {Component, inject, input, output} from '@angular/core';
import {AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, Validators} from '@angular/forms';
import {customerDetailsControls, customerFields, customerInputTypes, nonBlank, type CustomerDetails} from './customer-details-form';

const [username, email, ...personalFields] = customerFields;
const registrationFields = [
  username,
  email,
  {key: 'password', label: 'Passwort'},
  ...personalFields,
  {key: 'confirmation', label: 'Passwort wiederholen'}
] as const;
type RegistrationFieldKey = typeof registrationFields[number]['key'];
export type CustomerRegistration = CustomerDetails & {password: string; privacyAcknowledged: boolean};

function registrationPassword(control: AbstractControl<string>) {
  const password = control.value;
  return password.length >= 8 && new TextEncoder().encode(password).length <= 72 ? null : {passwordLength: true};
}

function matchingPasswords(group: AbstractControl) {
  return group.get('password')?.value === group.get('confirmation')?.value ? null : {passwordMismatch: true};
}

@Component({
  selector: 'vag-customer-registration-form',
  standalone: true,
  imports: [ReactiveFormsModule],
  template: `
    <form id="vag-sign-up" [formGroup]="form" autocomplete="off" novalidate (ngSubmit)="submit()">
      @for (field of fields; track field.key) {
        @let invalid = fieldIsInvalid(field.key);
        <label [for]="'sign-up-' + field.key">{{field.label}}</label>
        <input [id]="'sign-up-' + field.key" [name]="'sign-up-' + field.key" [formControlName]="field.key" required
               [type]="inputTypes[field.key] ?? 'text'"
               [attr.inputmode]="field.key === 'zipCode' ? 'numeric' : null"
               [attr.autocomplete]="inputTypes[field.key] === 'password' ? 'new-password' : 'off'"
               [class.registration-field-invalid]="invalid"
               [attr.aria-invalid]="invalid ? 'true' : null"
               [attr.aria-describedby]="invalid ? 'registration-form-error' : null">
      }

      @let missingConsent = submitted && form.controls.privacyAcknowledged.invalid;
      <label class="privacy-confirmation">
        <input id="sign-up-privacy" name="sign-up-privacy" type="checkbox" formControlName="privacyAcknowledged" required
               [class.registration-field-invalid]="missingConsent"
               [attr.aria-invalid]="missingConsent ? 'true' : null"
               [attr.aria-describedby]="missingConsent ? 'registration-form-error' : null">
        Ich akzeptiere die <a href="#/terms" target="_blank" rel="noopener">Nutzungsbedingungen der Demo</a> und habe den <a href="#/privacy" target="_blank" rel="noopener">Datenschutzhinweis der Demo</a> gelesen.
      </label>

      <button type="submit" [disabled]="saving()">Registrieren</button>
      <button type="button" [disabled]="saving()" (click)="cancelled.emit()">Abbrechen</button>
      <button type="button" [disabled]="saving()" (click)="signIn.emit()">Zur Anmeldung</button>
      @if (submitted && form.invalid) {
        <p id="registration-form-error" class="registration-form-error" role="alert">Bitte füllen Sie alle Pflichtfelder aus.</p>
      }
    </form>
  `,
  styles: `
    button + button { margin-inline-start: .25rem; }
    .registration-field-invalid { border-color: #c62828; }
    .registration-field-invalid[type='checkbox'] { outline: 1px solid #c62828; outline-offset: 2px; }
    .registration-form-error { color: #b71c1c; margin: 12px 0 0; }
  `
})
export class CustomerRegistrationFormComponent {
  private readonly builder = inject(NonNullableFormBuilder);
  readonly saving = input(false);
  readonly registered = output<CustomerRegistration>();
  readonly cancelled = output<void>();
  readonly signIn = output<void>();
  readonly fields = registrationFields;
  readonly inputTypes: Partial<Record<RegistrationFieldKey, string>> = {
    ...customerInputTypes,
    password: 'password',
    confirmation: 'password'
  };
  readonly form = this.builder.group({
    ...customerDetailsControls(this.builder),
    password: this.builder.control('', [nonBlank, registrationPassword]),
    confirmation: this.builder.control('', nonBlank),
    privacyAcknowledged: this.builder.control(false, Validators.requiredTrue)
  }, {validators: matchingPasswords});
  submitted = false;

  fieldIsInvalid(key: RegistrationFieldKey): boolean {
    return this.submitted && (this.form.controls[key].invalid || (key === 'confirmation' && this.form.hasError('passwordMismatch')));
  }

  submit(): void {
    if (this.saving()) return;

    this.submitted = true;
    this.form.controls.birthdate.updateValueAndValidity();
    if (this.form.invalid) return;

    const {zipCode, confirmation, ...registration} = this.form.getRawValue();
    this.registered.emit({...registration, zipCode: Number(zipCode)});
  }
}
