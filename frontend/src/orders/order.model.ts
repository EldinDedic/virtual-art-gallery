export type OrderType = 'BUYING' | 'RENTING';
export type TestOutcome = 'APPROVED' | 'DECLINED' | 'CANCELLED';
export type StaffAction = 'ACCEPT' | 'REJECT' | 'CANCEL' | 'SHIP' | 'COMPLETE';

export interface CartLine {
  artworkId: number;
  title: string;
  type: OrderType;
  rentFrom: string | null;
  rentThrough: string | null;
  amount: number;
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
