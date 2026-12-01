export const TICKET_CATEGORIES = [
  'PLUMBING',
  'ELECTRICAL',
  'HVAC',
  'APPLIANCE',
  'STRUCTURAL',
  'PEST_CONTROL',
  'GENERAL',
] as const;

export type TicketCategory = (typeof TICKET_CATEGORIES)[number];

export const TICKET_PRIORITIES = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'] as const;

export type TicketPriority = (typeof TICKET_PRIORITIES)[number];

export const TICKET_STATUSES = ['OPEN', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED'] as const;

export type TicketStatus = (typeof TICKET_STATUSES)[number];

export const MAINTENANCE_TICKET_SORT_BY = ['CREATED_AT', 'PRIORITY'] as const;

export type MaintenanceTicketSortBy = (typeof MAINTENANCE_TICKET_SORT_BY)[number];

export const SORT_DIRECTIONS = ['ASC', 'DESC'] as const;

export type SortDirection = (typeof SORT_DIRECTIONS)[number];

export interface CreateMaintenanceTicketRequest {
  propertyId: number;
  category: TicketCategory;
  priority: TicketPriority;
  title: string;
  description: string;
  preferredVisitTime?: string | null;
}

export interface AssignMaintenanceTicketRequest {
  staffId: number;
}

export interface MaintenanceStaffOptionResponse {
  id: number;
  username: string;
}

export interface MaintenanceTicketResponse {
  id: number;
  propertyId: number;
  contractId: number;
  tenantId: number;
  assignedStaffId: number | null;
  category: TicketCategory;
  priority: TicketPriority;
  status: TicketStatus;
  title: string;
  description: string;
  preferredVisitTime: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface MaintenanceTicketHistoryResponse {
  id: number;
  ticketId: number;
  previousStatus: TicketStatus | null;
  newStatus: TicketStatus;
  assignedStaffId: number | null;
  changedBy: string;
  occurredAt: string;
}

export interface MaintenanceTicketQuery {
  propertyId?: number | null;
  status?: TicketStatus | null;
  priority?: TicketPriority | null;
  category?: TicketCategory | null;
  sortBy?: MaintenanceTicketSortBy | null;
  sortDir?: SortDirection | null;
  page?: number | null;
  size?: number | null;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
