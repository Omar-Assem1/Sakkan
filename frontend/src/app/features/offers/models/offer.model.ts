import { PropertyCurrency } from '../../properties/models/property.model';

export interface CreateOfferRequest {
  propertyId: number;
  amount: number;
  currency: PropertyCurrency;
  message?: string | null;
}

export interface OfferResponse {
  id: number;
  propertyId: number;
  buyerId: number;
  amount: number;
  currency: PropertyCurrency;
  message?: string | null;
  status: string;
  expiresAt: string;
  createdAt: string;
  updatedAt: string;
  locationName?: string | null;
  amenityNames?: string[];
}
