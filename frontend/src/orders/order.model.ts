export type OrderType = 'BUYING' | 'RENTING';
export type TestOutcome = 'APPROVED' | 'DECLINED' | 'CANCELLED';
export type StaffAction = 'CANCEL';
export type InspectionCheck = 'IDENTITY' | 'ORDER' | 'PAYMENT' | 'DEPOSIT' | 'ARTWORK' | 'CONDITION' | 'RELEASE' | 'COMPARISON' | 'DOCUMENTATION';
export type ReturnCondition = 'NO_DAMAGE' | 'MINOR_DAMAGE' | 'MAJOR_DAMAGE';
export type InspectionType = 'rental-pickup' | 'rental-return' | 'sale-pickup';
export type QrPurpose = 'SALE_PICKUP' | 'RENTAL_PICKUP' | 'RENTAL_RETURN';
export interface ScanResult {
  proof: string;
  customerId: number;
  username: string;
  firstname: string;
  lastname: string;
  birthdate: string | null;
  orderId: number;
  title: string;
  total: number;
  paymentStatus: 'SIMULATED';
}

export interface InspectionConfirmation {
  proof: string;
  checks: InspectionCheck[];
  condition?: ReturnCondition;
  notes?: string;
}
export type RentalUpdate =
  | {id: number; artworkId: number; action: 'pickup' | 'handover'; inspection: InspectionConfirmation}
  | {id: number; artworkId: number; action: 'deposit-transfer' | 'damage-review'};

export interface DepositNotice {
  orderId: number;
  artworkId: number;
  artworkTitle: string;
  amount: number;
  expiresAt: string;
}

export interface CartLine {
  artworkId: number;
  title: string;
  type: OrderType;
  rentFrom: string | null;
  rentThrough: string | null;
  amount: number;
  depositAmount?: number | null;
  depositCharged?: boolean;
  depositCreditedOn?: string | null;
  rentalContinuation?: boolean;
  deliveryOn?: string | null;
  pickupOn?: string | null;
  scheduledReturnOn?: string | null;
  pickupReportable?: boolean;
  pickupReportedAt?: string | null;
  refundInitiatedAt?: string | null;
  continuationAvailable?: boolean;
  handoverReportable?: boolean;
  handedOverAt?: string | null;
  returnCondition?: ReturnCondition | null;
  returnNotes?: string | null;
  damageReviewedAt?: string | null;
  qrPurpose?: QrPurpose | null;
  qrToken?: string | null;
  simulationAllowed?: boolean;
  thumbnailUrl?: string | null;
}

export const returnConditionLabels: Record<ReturnCondition, string> = {
  NO_DAMAGE: 'No Damage', MINOR_DAMAGE: 'Minor Damage', MAJOR_DAMAGE: 'Major Damage'
};

export function hasOpenDamage(line: CartLine): boolean {
  return !!line.returnCondition && line.returnCondition !== 'NO_DAMAGE' && !line.damageReviewedAt;
}

export interface RentalQuote {
  rentalAmount: number;
  depositDue: number;
  paidDeposit: number | null;
  total: number;
  continuation: boolean;
  deliveryOn: string | null;
  pickupOn: string;
}

export interface OrderView {
  id: number;
  customerId: number;
  date: string;
  status: string;
  paymentStatus: 'SIMULATED';
  total: number;
  items: CartLine[];
  customerFirstname?: string | null;
  customerLastname?: string | null;
  customerUsername?: string | null;
}

export interface CheckoutResult {
  outcome: TestOutcome;
  order: OrderView | null;
}
