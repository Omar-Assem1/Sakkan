export type LeadStatus = 'NEW' | 'CONTACTED' | 'CLOSED';

export interface RecordLeadResponse {
  leadId: number;
  whatsappUrl: string;
}

export interface LeadResponse {
  id: number;
  propertyId: number;
  propertyTitle: string;
  userId: number | null;
  userName: string | null;
  userEmail: string | null;
  userPhone: string | null;
  status: LeadStatus;
  createdAt: string;
  updatedAt: string;
  whatsappUrl?: string;
}

export interface LeadPageResponse {
  content: LeadResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
