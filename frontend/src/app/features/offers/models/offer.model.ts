export type OfferStatus = 'PENDING' | 'COUNTERED' | 'ACCEPTED' | 'REJECTED' | 'EXPIRED';
export type OfferCurrency = 'EGP' | 'USD';

export interface Offer {
  id: number;
  propertyId: number;
  buyerId: number;
  amount: number;
  currency: OfferCurrency;
  message: string | null;
  status: OfferStatus;
  expiresAt: string;
  createdAt: string;
  updatedAt: string;
}

export interface OfferAction {
  amount: number;
  currency: OfferCurrency;
  message?: string;
  expiresAt?: string;
}
