import {AbstractControl, NonNullableFormBuilder, Validators} from '@angular/forms';

export const customerFields = [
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

export type CustomerField = typeof customerFields[number];
type CustomerFieldKey = CustomerField['key'];
export type CustomerDetails = Record<Exclude<CustomerFieldKey, 'zipCode'>, string> & {zipCode: number};

export const customerInputTypes: Partial<Record<CustomerFieldKey, string>> = {email: 'email', birthdate: 'date', phoneNumber: 'tel'};

export function nonBlank(control: AbstractControl<string>) {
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

export function customerDetailsControls(builder: NonNullableFormBuilder) {
  return {
    username: builder.control('', [nonBlank, Validators.maxLength(256)]),
    email: builder.control('', [
      nonBlank,
      Validators.maxLength(256),
      Validators.email,
      // Keep the address format accepted by the existing account endpoints.
      Validators.pattern(/^[a-zA-Z0-9_+&*-]+(?:\.[a-zA-Z0-9_+&*-]+)*@(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,7}$/)
    ]),
    firstname: builder.control('', [nonBlank, Validators.maxLength(256)]),
    lastname: builder.control('', [nonBlank, Validators.maxLength(256)]),
    birthdate: builder.control('', [Validators.required, pastBirthdate]),
    phoneNumber: builder.control('', [nonBlank, Validators.maxLength(20), Validators.pattern(/^\+?(?=[0-9 ./()-]*[0-9])[0-9 ./()-]+$/)]),
    street: builder.control('', [nonBlank, Validators.maxLength(255)]),
    houseNumber: builder.control('', [nonBlank, Validators.maxLength(255)]),
    zipCode: builder.control('', [nonBlank, Validators.pattern(/^[0-9]+$/), Validators.min(1), Validators.max(2147483647)]),
    city: builder.control('', [nonBlank, Validators.maxLength(255)]),
    country: builder.control('', [nonBlank, Validators.maxLength(255)])
  };
}
