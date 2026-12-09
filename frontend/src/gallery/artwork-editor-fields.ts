export interface EditorOption {
  value: string | number | boolean;
  label: string;
}

export interface ArtworkEditorField {
  key: string;
  label: string;
  type?: 'textarea' | 'number' | 'currency';
  required?: boolean;
  maxLength?: number;
  options?: EditorOption[];
}

const artistField: ArtworkEditorField = {key: 'artistId', label: 'Künstler', required: true};
const availabilityField: ArtworkEditorField = {
  key: 'availabilityStatus',
  label: 'Verfügbarkeit',
  options: [
    {value: 'BOTH', label: 'Kaufen und mieten'},
    {value: 'BUYING', label: 'Kaufen'},
    {value: 'RENTING', label: 'Mieten'},
    {value: 'NOT_AVAILABLE', label: 'Nicht verfügbar'}
  ]
};
const titleField: ArtworkEditorField = {key: 'title', label: 'Titel', required: true, maxLength: 255};
const descriptionField: ArtworkEditorField = {key: 'description', label: 'Beschreibung', maxLength: 255};
const sizeField: ArtworkEditorField = {key: 'size', label: 'Maße', required: true, maxLength: 255};
const yearField: ArtworkEditorField = {key: 'creationDate', label: 'Entstehungsjahr', maxLength: 255};
const dailyRentalLabel = 'Täglicher Mietsatz inkl. UST';
const yesNoOptions: EditorOption[] = [
  {value: true, label: 'Ja'},
  {value: false, label: 'Nein'}
];

export const staffArtworkFields: ArtworkEditorField[] = [
  titleField,
  descriptionField,
  {key: 'price', label: 'Kaufpreis', type: 'number', required: true},
  {key: 'rentPrice', label: dailyRentalLabel, type: 'number', required: true},
  sizeField,
  yearField,
  {key: 'techniqueName', label: 'Technik'},
  {key: 'materialNames', label: 'Materialien (mit Komma trennen)'},
  artistField,
  availabilityField
];

const artworkDetailDataFields: ArtworkEditorField[] = [
  sizeField,
  {key: 'details.weight', label: 'Gewicht', maxLength: 255},
  yearField,
  {key: 'details.creationPlace', label: 'Entstehungsort', maxLength: 255},
  {key: 'price', label: 'Kaufpreis inkl. UST', type: 'currency', required: true},
  {key: 'rentPrice', label: dailyRentalLabel, type: 'currency', required: true},
  descriptionField,
  {key: 'details.creationStory', label: 'Entstehungsgeschichte', type: 'textarea', maxLength: 4000},
  {key: 'details.artStyle', label: 'Kunststil', maxLength: 255},
  {key: 'details.motif', label: 'Motiv', maxLength: 255},
  {key: 'techniqueName', label: 'Maltechnik', maxLength: 255},
  {key: 'materialNames', label: 'Material'},
  {key: 'details.pictureSupport', label: 'Bildträger', maxLength: 255},
  {key: 'details.dominantColors', label: 'Dominante Farben', maxLength: 255},
  {key: 'details.framing', label: 'Rahmung', maxLength: 255},
  {key: 'details.artworkType', label: 'Werktyp', options: [
    {value: 'ORIGINAL', label: 'Original'},
    {value: 'PRINT', label: 'Kunstdruck'},
    {value: 'REPRODUCTION', label: 'Reproduktion'}
  ]},
  {key: 'details.uniquePiece', label: 'Unikat', options: yesNoOptions},
  {key: 'details.signed', label: 'Signiert', options: yesNoOptions},
  {key: 'details.signaturePosition', label: 'Position der Signatur', maxLength: 255},
  {key: 'details.certificateAvailable', label: 'Echtheitszertifikat', options: [
    {value: true, label: 'Vorhanden'},
    {value: false, label: 'Nicht vorhanden'}
  ]},
  {key: 'details.edition', label: 'Auflage bei Editionswerk', maxLength: 255},
  {key: 'details.previousOwner', label: 'Vorbesitzer', maxLength: 255},
  {key: 'details.exhibitionHistory', label: 'Ausstellungshistorie', type: 'textarea', maxLength: 4000},
  {key: 'details.literatureReferences', label: 'Literaturreferenzen', type: 'textarea', maxLength: 4000},
  {key: 'details.condition', label: 'Erhaltungszustand', maxLength: 255},
  {key: 'details.damage', label: 'Beschädigungen', type: 'textarea', maxLength: 4000},
  {key: 'details.restorations', label: 'Restaurierungen', type: 'textarea', maxLength: 4000},
  {key: 'details.wear', label: 'Gebrauchsspuren', type: 'textarea', maxLength: 4000},
  {key: 'details.frameCondition', label: 'Zustand des Rahmens', maxLength: 255},
  {key: 'details.conditionReport', label: 'Zustandsbericht', type: 'textarea', maxLength: 4000},
  {key: 'details.careInstructions', label: 'Pflegehinweise', type: 'textarea', maxLength: 4000},
  {key: 'details.recommendedEnvironment', label: 'Empfohlene Umgebung', type: 'textarea', maxLength: 4000}
];

export const adminArtworkFields = [artistField, titleField, availabilityField, ...artworkDetailDataFields];
export const artworkDetailFields = [artistField, ...artworkDetailDataFields];

export const artworkPriceFormat = new Intl.NumberFormat('de-AT', {
  style: 'currency',
  currency: 'EUR',
  maximumFractionDigits: 20
});

export function parseArtworkPrice(value: string): number | null {
  const amount = value.trim().replace(/^€\s*|\s*€$/g, '');
  const germanAmount = /^(?:\d+|\d{1,3}(?:\.\d{3})+)(?:,\d+)?$/;
  const decimalAmount = /^\d+\.\d+$/;
  const normalized = germanAmount.test(amount) ? amount.replaceAll('.', '').replace(',', '.') : amount;
  const parsed = Number(normalized);
  return (germanAmount.test(amount) || decimalAmount.test(amount)) && Number.isFinite(parsed) ? parsed : null;
}
