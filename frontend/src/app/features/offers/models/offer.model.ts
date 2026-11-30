import { PropertyCurrency } from '../../properties/models/property.model';

export type OfferStatus =
  | 'PENDING'
  | 'COUNTERED'
  | 'ACCEPTED'
  | 'REJECTED'
  | 'EXPIRED';

export type OfferCurrency = PropertyCurrency;

export interface CreateOfferRequest {
  propertyId: number;
  amount: number;
  currency: PropertyCurrency;
  message?: string | null;
  expiresAt?: string | null;
}

export interface OfferResponse {
  id: number;
  propertyId: number;
  buyerId: number;
  amount: number;
  currency: PropertyCurrency;
  message: string | null;
  status: OfferStatus;
  expiresAt: string;
  createdAt: string;
  updatedAt: string;
  locationName?: string | null;
  amenityNames?: string[];
}

export type Offer = OfferResponse;

export interface OfferAction {
  amount: number;
  currency: PropertyCurrency;
  message?: string | null;
  expiresAt?: string | null;
}