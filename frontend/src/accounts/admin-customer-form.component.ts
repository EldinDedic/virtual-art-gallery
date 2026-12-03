import {Component, inject, input, output} from '@angular/core';
import {AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, Validators} from '@angular/forms';

const customerFields = [
  {key: 'username', label: 'Benutzername', requiredMessage: 'Bitte geben Sie einen Benutzernamen ein.'},
  {key: 'email', label: 'E-Mail', requiredMessage: 'Bitte geben Sie eine E-Mail-Adresse ein.'},
  {key: 'firstname', label: 'Vorname', requiredMessage: 'Bitte geben Sie einen Vornamen ein.'},
  {key: 'lastname', label: 'Nachname', requiredMessage: 'Bitte geben Sie einen Nachnamen ein.'},
  {key: 'birthdate', label: 'Geburtsdatum', requiredMessage: 'Bitte geben Sie ein Geburtsdatum ein.'},
  {key: 'phoneNumber', label: 'Telefon', requiredMessage: 'Bitte geben Sie eine Telefonnummer ein.'},
  {key: 'street', label: 'Straße', requiredMessage: 'Bitte geben Sie eine Straße ein.'},
  {key: 'houseNumber', label: 'Hausnummer', requiredMessage: 'Bitte geben Sie eine Hausnummer ein.'},
  {key: 'zipCode', label: 'Postleitzahl', requiredMessage: 'Bitte geben Sie eine Postleitzahl ein.'},
  {key: 'city', label: 'Ort', requiredMessage: 'Bitte geben Sie einen Ort ein.'},
  {key: 'country', label: 'Land', requiredMessage: 'Bitte geben Sie ein Land ein.'}
] as const;

type CustomerField = typeof customerFields[number];
type CustomerFieldKey = CustomerField['key'];
export type AdminCustomerCreation = Record<Exclude<CustomerFieldKey, 'zipCode'>, string> & {zipCode: number};

function nonBlank(control: AbstractControl<string>) {
  return control.value.trim().length ? null : {required: true};
}

function pastBirthdate(control: AbstractControl<string>) {
  if (!control.value) return null;

  const date = new Date(`${control.value}T00:00:00Z`);
  const now = new Date();
  const today = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate());
  return date.getTime() < today && date.toISOString().slice(0, 10) === control.value
    ? null
    : {birthdate: true};
}

@Component({
  selector: 'vag-admin-customer-form',
  standalone: true,
  imports: [ReactiveFormsModule],
  template: `
    <form #editor [formGroup]="form" (ngSubmit)="submit(editor)" novalidate>
      @for (field of fields; track field.key) {
        @let error = fieldError(field);
        <label [for]="field.key">{{field.label}} <span aria-hidden="true">*</span></label>
        <input [id]="field.key" [name]="field.key" [formControlName]="field.key" required
               [type]="inputTypes[field.key] ?? 'text'"
               [attr.inputmode]="field.key === 'zipCode' ? 'numeric' : null"
               [class.customer-input-invalid]="error"
               [attr.aria-invalid]="error ? 'true' : null"
               [attr.aria-describedby]="error ? field.key + '-error' : null">
        @if (error) {
          <p class="customer-field-error" [id]="field.key + '-error'">{{error}}</p>
        }
      }
      <button type="submit" [disabled]="saving()">Speichern</button>
      <button type="button" [disabled]="saving()" (click)="cancelled.emit()">Abbrechen</button>
      @if (submitted && hasMissingFields) {
        <p class="customer-required-error" role="alert">Bitte füllen Sie alle Pflichtfelder aus.</p>
      }
    </form>
  `,
  styles: `
    button + button { margin-inline-start: .25rem; }
    .customer-input-invalid { border-color: #c62828; margin-block-end: 4px; }
    .customer-field-error, .customer-required-error { color: #b71c1c; }
    .customer-field-error { margin: 0 0 24px; }
    .customer-required-error { margin: 12px 0 0; }
  `
})
export class AdminCustomerFormComponent {
  private readonly builder = inject(NonNullableFormBuilder);
  readonly saving = input(false);
  readonly saved = output<AdminCustomerCreation>();
  readonly cancelled = output<void>();
  readonly fields = customerFields;
  readonly inputTypes: Partial<Record<CustomerFieldKey, string>> = {email: 'email', birthdate: 'date', phoneNumber: 'tel'};
  readonly form = this.builder.group({
    username: ['', [nonBlank, Validators.maxLength(256)]],
    email: ['', [
      nonBlank,
      Validators.maxLength(256),
      Validators.email,
      // Keep the address format accepted by the existing account endpoint.
      Validators.pattern(/^[a-zA-Z0-9_+&*-]+(?:\.[a-zA-Z0-9_+&*-]+)*@(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,7}$/)
    ]],
    firstname: ['', [nonBlank, Validators.maxLength(256)]],
    lastname: ['', [nonBlank, Validators.maxLength(256)]],
    birthdate: ['', [Validators.required, pastBirthdate]],
    phoneNumber: ['', [nonBlank, Validators.maxLength(20), Validators.pattern(/^\+?(?=[0-9 ./()-]*[0-9])[0-9 ./()-]+$/)]],
    street: ['', [nonBlank, Validators.maxLength(255)]],
    houseNumber: ['', [nonBlank, Validators.maxLength(255)]],
    zipCode: ['', [nonBlank, Validators.pattern(/^[0-9]+$/), Validators.min(1), Validators.max(2147483647)]],
    city: ['', [nonBlank, Validators.maxLength(255)]],
    country: ['', [nonBlank, Validators.maxLength(255)]]
  });
  submitted = false;

  get hasMissingFields(): boolean {
    return this.fields.some(({key}) => this.form.controls[key].hasError('required'));
  }

  fieldError(field: CustomerField): string | null {
    const control = this.form.controls[field.key];
    if (!this.submitted || control.valid) return null;
    if (control.hasError('required')) return field.requiredMessage;
    if (control.hasError('maxlength')) return 'Die Eingabe ist zu lang.';
    switch (field.key) {
      case 'email': return 'Bitte geben Sie eine gültige E-Mail-Adresse ein.';
      case 'birthdate': return 'Bitte geben Sie ein gültiges Geburtsdatum in der Vergangenheit ein.';
      case 'phoneNumber': return 'Bitte geben Sie eine gültige Telefonnummer ein.';
      case 'zipCode': return 'Bitte geben Sie eine gültige Postleitzahl ein.';
      default: return null;
    }
  }

  submit(editor: HTMLFormElement): void {
    if (this.saving()) return;

    this.submitted = true;
    this.form.controls.birthdate.updateValueAndValidity();
    if (this.form.invalid) {
      const firstInvalid = this.fields.find(({key}) => this.form.controls[key].invalid);
      if (firstInvalid) {
        requestAnimationFrame(() => {
          const field = editor.querySelector<HTMLInputElement>(`[name="${firstInvalid.key}"]`);
          field?.focus({preventScroll: true});
          field?.scrollIntoView({block: 'center'});
        });
      }
      return;
    }

    const {zipCode, ...customer} = this.form.getRawValue();
    this.saved.emit({...customer, zipCode: Number(zipCode)});
  }
}
