export const CONTRACT_STATUSES = ['DRAFT', 'ACTIVE', 'COMPLETED', 'TERMINATED'] as const;

export type ContractStatus = (typeof CONTRACT_STATUSES)[number];

export type ContractCurrency = 'EGP' | 'USD';

export interface CreateContractRequest {
  offerId: number;
  startDate: string;
  endDate: string;
}

export interface ContractResponse {
  id: number;
  offerId: number;
  propertyId: number;
  ownerId: number;
  tenantId: number;
  startDate: string;
  endDate: string;
  monthlyRent: number;
  currency: ContractCurrency | string;
  status: ContractStatus;
  createdAt: string;
  updatedAt: string;
  locationName: string | null;
  amenityNames: string[];
}

export interface ContractListQuery {
  status?: ContractStatus | null;
  page?: number | null;
  size?: number | null;
}

export interface ContractPageResponse {
  content: ContractResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface OfferSummary {
  id: number;
  propertyId: number;
  buyerId: number;
  amount: number;
  currency: ContractCurrency | string;
  status: string;
  locationName?: string | null;
}
