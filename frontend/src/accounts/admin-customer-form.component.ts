import {Component, inject, input, output} from '@angular/core';
import {NonNullableFormBuilder, ReactiveFormsModule} from '@angular/forms';
import {customerDetailsControls, customerFields, customerInputTypes, type CustomerDetails, type CustomerField} from './customer-details-form';

export type AdminCustomerCreation = CustomerDetails;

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
  readonly inputTypes = customerInputTypes;
  readonly form = this.builder.group(customerDetailsControls(this.builder));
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
