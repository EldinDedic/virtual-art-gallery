export type OrderType = 'BUYING' | 'RENTING';
export type TestOutcome = 'APPROVED' | 'DECLINED' | 'CANCELLED';
export type StaffAction = 'ACCEPT' | 'REJECT' | 'CANCEL' | 'SHIP' | 'COMPLETE';
export type RentalAction = 'pickup' | 'deposit-transfer';
export interface RentalUpdate {
  id: number;
  artworkId: number;
  action: RentalAction;
}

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
  pickupReportable?: boolean;
  pickupReportedAt?: string | null;
  refundInitiatedAt?: string | null;
  continuationAvailable?: boolean;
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
}

export interface CheckoutResult {
  outcome: TestOutcome;
  order: OrderView | null;
}
