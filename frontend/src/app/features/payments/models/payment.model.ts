export const PAYMENT_STATUSES = ['PENDING', 'PAID', 'OVERDUE'] as const;

export type PaymentStatus = (typeof PAYMENT_STATUSES)[number];

export type PaymentCurrency = 'EGP' | 'USD';

export interface PaymentResponse {
  id: number;
  contractId: number;
  periodStart: string;
  periodEnd: string;
  dueDate: string;
  amount: number;
  currency: PaymentCurrency | string;
  status: PaymentStatus;
  paidAt: string | null;
}

export interface PaymentHistoryFilters {
  status?: PaymentStatus | null;
  contractId?: number | null;
  from?: string | null;
  to?: string | null;
  page?: number | null;
  size?: number | null;
}

export interface PaymentPageResponse {
  content: PaymentResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
