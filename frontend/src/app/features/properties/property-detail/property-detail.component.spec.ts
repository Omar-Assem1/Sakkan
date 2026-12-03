import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { of, Subject } from 'rxjs';
import { LanguageService } from '../../../core/services/language.service';
import { TokenStorageService } from '../../../core/services/token-storage.service';
import { ViewingSlotService } from '../../viewings/services/viewing-slot.service';
import { ViewingService } from '../../viewings/services/viewing.service';
import { LeadService } from '../../leads/services/lead.service';
import { MaintenanceService } from '../../maintenance/services/maintenance.service';
import { OfferService } from '../../offers/services/offer.service';
import { PropertyResponse } from '../models/property.model';
import { PropertyImageService } from '../services/property-image.service';
import { PropertyService } from '../services/property.service';
import { PropertyDetailComponent } from './property-detail.component';

function createJwt(payload: Record<string, unknown>): string {
  const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const body = btoa(JSON.stringify(payload));
  return `${header}.${body}.sig`;
}

const MOCK_PROPERTY: PropertyResponse = {
  id: 42,
  ownerId: 10,
  title: 'Penthouse in Fifth Settlement',
  description: 'Panoramic view over New Cairo',
  purpose: 'SALE',
  propertyTypeId: 1,
  locationId: 10,
  price: 7500000,
  currency: 'EGP',
  bedrooms: 4,
  bathrooms: 3,
  areaSqm: 260,
  amenityIds: [1, 3],
  status: 'PUBLISHED',
  createdAt: '2026-11-18T10:00:00Z',
};

describe('PropertyDetailComponent', () => {
  let fixture: ComponentFixture<PropertyDetailComponent>;
  let component: PropertyDetailComponent;
  let propertyServiceSpy: {
    getProperty: ReturnType<typeof vi.fn>;
    getLocations: ReturnType<typeof vi.fn>;
    getPropertyTypes: ReturnType<typeof vi.fn>;
    getAmenities: ReturnType<typeof vi.fn>;
    publishProperty: ReturnType<typeof vi.fn>;
    archiveProperty: ReturnType<typeof vi.fn>;
  };
  let imageServiceSpy: { list: ReturnType<typeof vi.fn> };
  let slotServiceSpy: { getSlots: ReturnType<typeof vi.fn> };
  let viewingServiceSpy: { requestViewing: ReturnType<typeof vi.fn> };
  let leadServiceSpy: { recordWhatsAppLead: ReturnType<typeof vi.fn> };
  let offerServiceSpy: { createOffer: ReturnType<typeof vi.fn> };
  let maintenanceServiceSpy: {
    createTicket: ReturnType<typeof vi.fn>;
    listTickets: ReturnType<typeof vi.fn>;
    listAvailableStaff: ReturnType<typeof vi.fn>;
  };
  let tokenStorage: TokenStorageService;

  beforeEach(async () => {
    localStorage.clear();
    propertyServiceSpy = {
      getProperty: vi.fn().mockReturnValue(of(MOCK_PROPERTY)),
      getLocations: vi.fn().mockReturnValue(
        of([
          { id: 1, nameEn: 'Cairo', nameAr: 'القاهرة', type: 'GOVERNORATE', parentId: null },
          { id: 4, nameEn: 'New Cairo', nameAr: 'القاهرة الجديدة', type: 'CITY', parentId: 1 },
          { id: 10, nameEn: 'Fifth Settlement', nameAr: 'التجمع الخامس', type: 'DISTRICT', parentId: 4 },
        ]),
      ),
      getPropertyTypes: vi
        .fn()
        .mockReturnValue(of([{ id: 1, code: 'APARTMENT', nameEn: 'Apartment', nameAr: 'شقة' }])),
      getAmenities: vi.fn().mockReturnValue(
        of([
          { id: 1, nameEn: 'Air conditioning', nameAr: 'تكييف' },
          { id: 3, nameEn: 'Elevator', nameAr: 'مصعد' },
        ]),
      ),
      publishProperty: vi.fn().mockReturnValue(of({ ...MOCK_PROPERTY, status: 'PUBLISHED' })),
      archiveProperty: vi.fn().mockReturnValue(of({ ...MOCK_PROPERTY, status: 'ARCHIVED' })),
    };
    imageServiceSpy = {
      list: vi.fn().mockReturnValue(
        of([
          {
            id: 1,
            url: '/api/property-images/1-full.jpg',
            thumbnailUrl: '/api/property-images/1-thumb.jpg',
            mimeType: 'image/jpeg',
            fileSize: 12000,
            displayOrder: 0,
            primary: true,
            createdAt: '2026-11-18T10:00:00Z',
          },
        ]),
      ),
    };
    slotServiceSpy = {
      getSlots: vi.fn().mockReturnValue(
        of([
          {
            id: 77,
            propertyId: 42,
            createdBy: 10,
            startTime: '2026-12-15T10:00:00Z',
            endTime: '2026-12-15T11:00:00Z',
            createdAt: '2026-11-18T10:00:00Z',
          },
        ]),
      ),
    };
    viewingServiceSpy = {
      requestViewing: vi.fn().mockReturnValue(
        of({
          id: 500,
          slotId: 77,
          propertyId: 42,
          buyerId: 99,
          status: 'REQUESTED',
          notes: 'See you there',
          createdAt: '2026-11-20T10:00:00Z',
          updatedAt: '2026-11-20T10:00:00Z',
        }),
      ),
    };
    leadServiceSpy = { recordWhatsAppLead: vi.fn().mockReturnValue(new Subject()) };
    offerServiceSpy = { createOffer: vi.fn().mockReturnValue(of({})) };
    maintenanceServiceSpy = {
      createTicket: vi.fn().mockReturnValue(
        of({
          id: 777,
          propertyId: 42,
          contractId: 12,
          tenantId: 25,
          assignedStaffId: null,
          category: 'PLUMBING',
          priority: 'HIGH',
          status: 'OPEN',
          title: 'Pipe leak',
          description: 'Leaking pipe under sink.',
          preferredVisitTime: null,
          createdAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-01T10:00:00Z',
        }),
      ),
      listTickets: vi.fn().mockReturnValue(
        of({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 }),
      ),
      listAvailableStaff: vi.fn().mockReturnValue(of([])),
    };

    await TestBed.configureTestingModule({
      imports: [
        PropertyDetailComponent,
        TranslocoTestingModule.forRoot({
          langs: {
            en: {
              MAINTENANCE: {
                PROPERTY_ENTRY: {
                  REPORT_ISSUE: 'Report Maintenance Issue',
                  VIEW_TICKETS: 'Maintenance Tickets',
                  MODAL_TITLE: 'Report Maintenance Issue',
                  TICKETS_MODAL_TITLE: 'Maintenance Tickets — Property #{{ id }}',
                  MODAL_CLOSE: 'Close modal',
                  TICKET_SUBMITTED: 'Maintenance ticket #{{ id }} has been submitted for this property.',
                  VIEW_MY_TICKETS: 'View My Tickets',
                },
                FORM: {
                  PROPERTY_BADGE: 'Property #{{ id }}',
                },
              },
            },
            ar: {},
          },
          translocoConfig: { availableLangs: ['en', 'ar'], defaultLang: 'en' },
        }),
      ],
      providers: [
        provideRouter([]),
        LanguageService,
        TokenStorageService,
        { provide: PropertyService, useValue: propertyServiceSpy },
        { provide: PropertyImageService, useValue: imageServiceSpy },
        { provide: ViewingSlotService, useValue: slotServiceSpy },
        { provide: ViewingService, useValue: viewingServiceSpy },
        { provide: LeadService, useValue: leadServiceSpy },
        { provide: OfferService, useValue: offerServiceSpy },
        { provide: MaintenanceService, useValue: maintenanceServiceSpy },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: {
                get: (key: string) => (key === 'id' ? '42' : null),
              },
            },
          },
        },
      ],
    }).compileComponents();

    tokenStorage = TestBed.inject(TokenStorageService);
    fixture = TestBed.createComponent(PropertyDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  afterEach(() => {
    localStorage.clear();
  });

  it('loads property details, images, slots, and resolves location hierarchy path', () => {
    expect(propertyServiceSpy.getProperty).toHaveBeenCalledWith(42);
    expect(imageServiceSpy.list).toHaveBeenCalledWith(42);
    expect(slotServiceSpy.getSlots).toHaveBeenCalledWith(42);
    expect(component.property()?.title).toBe('Penthouse in Fifth Settlement');
    expect(component.locationPath()).toBe('Cairo › New Cairo › Fifth Settlement');
    expect(component.propertyAmenities().length).toBe(2);
    expect(
      fixture.nativeElement.querySelector('[data-testid="detail-title"]')?.textContent,
    ).toContain('Penthouse in Fifth Settlement');
  });

  it('records the WhatsApp lead for the displayed property', () => {
    const button = fixture.nativeElement.querySelector('[data-testid="detail-whatsapp-btn"]') as HTMLButtonElement;
    expect(button).toBeTruthy();
    button.click();
    expect(leadServiceSpy.recordWhatsAppLead).toHaveBeenCalledWith(42);
  });

  it('books a viewing slot when authenticated', () => {
    tokenStorage.saveToken('jwt-token');
    tokenStorage.saveRole('BUYER_TENANT');
    component.bookingNotes.set('See you there');

    component.bookViewing();
    fixture.detectChanges();

    expect(viewingServiceSpy.requestViewing).toHaveBeenCalledWith({
      slotId: 77,
      notes: 'See you there',
    });
    expect(component.bookingSuccess()).toBe(true);
  });

  it('keeps the offer submit button enabled when the selected expiry is in the past', () => {
    tokenStorage.saveRole('BUYER_TENANT');
    tokenStorage.saveToken(createJwt({ sub: '99', roles: ['BUYER_TENANT'] }));
    component.offerAmount.set(500000);
    component.offerExpiry.set('2020-01-01T10:00');
    fixture.detectChanges();

    component.submitOffer();
    fixture.detectChanges();

    const submitButton = fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(component.offerError()).toBe('OFFERS.ERRORS.EXPIRY');
    expect(component.submittingOffer()).toBe(false);
    expect(offerServiceSpy.createOffer).not.toHaveBeenCalled();
    expect(submitButton.disabled).toBe(false);
  });

  it('allows owner to archive and republish a property and hides Request Viewing panel for own property', () => {
    tokenStorage.saveRole('OWNER');
    tokenStorage.saveToken(createJwt({ sub: '10', roles: ['OWNER'] }));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="request-viewing-panel"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-book-btn"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="owner-availability-panel"]')).toBeTruthy();

    const archiveBtn = fixture.nativeElement.querySelector(
      '[data-testid="detail-archive-btn"]',
    ) as HTMLButtonElement;
    expect(archiveBtn).toBeTruthy();
    archiveBtn.click();
    fixture.detectChanges();

    expect(propertyServiceSpy.archiveProperty).toHaveBeenCalledWith(42);
    expect(component.property()?.status).toBe('ARCHIVED');

    const publishBtn = fixture.nativeElement.querySelector(
      '[data-testid="detail-publish-btn"]',
    ) as HTMLButtonElement;
    expect(publishBtn).toBeTruthy();
    publishBtn.click();
    fixture.detectChanges();

    expect(propertyServiceSpy.publishProperty).toHaveBeenCalledWith(42);
    expect(component.property()?.status).toBe('PUBLISHED');
  });

  it('shows Request Viewing panel and hides owner actions for a different owner', () => {
    tokenStorage.saveRole('OWNER');
    tokenStorage.saveToken(createJwt({ sub: '99', roles: ['OWNER'] }));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="request-viewing-panel"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="owner-availability-panel"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-edit-btn"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-archive-btn"]')).toBeNull();
  });

  it('shows the offer form only to BUYER_TENANT and submits through OfferService', () => {
    expect(fixture.nativeElement.querySelector('[data-testid="detail-offer-form"]')).toBeNull();

    tokenStorage.saveRole('ADMIN');
    tokenStorage.saveToken(createJwt({ sub: '50', roles: ['ADMIN'] }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-offer-form"]')).toBeNull();

    tokenStorage.saveRole('OWNER');
    tokenStorage.saveToken(createJwt({ sub: '10', roles: ['OWNER'] }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-offer-form"]')).toBeNull();

    tokenStorage.saveRole('BUYER_TENANT');
    tokenStorage.saveToken(createJwt({ sub: '25', roles: ['BUYER_TENANT'] }));
    fixture.detectChanges();

    const offerForm = fixture.nativeElement.querySelector('[data-testid="detail-offer-form"]');
    expect(offerForm).toBeTruthy();

    component.offerAmount.set(7_000_000);
    component.offerMessage.set('Serious buyer');
    component.submitOffer();

    expect(offerServiceSpy.createOffer).toHaveBeenCalledWith(
      42,
      7_000_000,
      'EGP',
      'Serious buyer',
      undefined,
    );
    expect(component.offerSent()).toBe(true);
  });

  it('disables WhatsApp button when contactPhone is explicitly null', () => {
    propertyServiceSpy.getProperty.mockReturnValue(
      of({ ...MOCK_PROPERTY, contactPhone: null }),
    );
    component.ngOnInit();
    fixture.detectChanges();

    const whatsappBtn = fixture.nativeElement.querySelector(
      '[data-testid="detail-whatsapp-btn"]',
    ) as HTMLButtonElement;
    expect(whatsappBtn).toBeTruthy();
    expect(whatsappBtn.disabled).toBe(true);
  });

  it('hides Make Offer button when listing is not PUBLISHED and handles empty gallery', () => {
    imageServiceSpy.list.mockReturnValue(of([]));
    propertyServiceSpy.getProperty.mockReturnValue(
      of({ ...MOCK_PROPERTY, status: 'RENTED', images: [] }),
    );
    tokenStorage.saveRole('BUYER_TENANT');
    tokenStorage.saveToken(createJwt({ sub: '25', roles: ['BUYER_TENANT'] }));
    component.ngOnInit();
    fixture.detectChanges();

    expect(component.images().length).toBe(0);
    expect(fixture.nativeElement.querySelector('[data-testid="detail-make-offer-btn"]')).toBeNull();
  });

  it('uses strictly logical Tailwind CSS classes', () => {
    const allElements = fixture.nativeElement.querySelectorAll('*');
    allElements.forEach((el: Element) => {
      const cls = typeof el.className === 'string' ? el.className : el.getAttribute('class') || '';
      expect(cls).not.toMatch(
        /\b(ml-|mr-|pl-|pr-|text-left|text-right|left-|right-|border-l|border-r)/,
      );
    });
  });

  it('hides tenant maintenance triggers on SALE listings and shows Report Maintenance Issue modal + dismissible banner for BUYER_TENANT on RENT listings', () => {
    expect(fixture.nativeElement.querySelector('[data-testid="detail-report-maintenance-btn"]')).toBeNull();

    tokenStorage.saveRole('BUYER_TENANT');
    tokenStorage.saveToken(createJwt({ sub: '25', roles: ['BUYER_TENANT'] }));
    fixture.detectChanges();

    // Default MOCK_PROPERTY has purpose: 'SALE' -> tenant maintenance actions stay hidden
    expect(fixture.nativeElement.querySelector('[data-testid="detail-report-maintenance-btn"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-view-tickets-btn"]')).toBeNull();

    propertyServiceSpy.getProperty.mockReturnValue(of({ ...MOCK_PROPERTY, purpose: 'RENT' }));
    component.ngOnInit();
    fixture.detectChanges();

    const triggerBtn = fixture.nativeElement.querySelector(
      '[data-testid="detail-report-maintenance-btn"]',
    ) as HTMLButtonElement;
    expect(triggerBtn).toBeTruthy();

    triggerBtn.click();
    fixture.detectChanges();

    const dialog = fixture.nativeElement.querySelector('[data-testid="maintenance-modal-dialog"]');
    expect(dialog).toBeTruthy();
    expect(dialog.getAttribute('role')).toBe('dialog');
    expect(dialog.getAttribute('aria-modal')).toBe('true');
    expect(fixture.nativeElement.querySelector('[data-testid="locked-property-badge"]')?.textContent).toContain('42');

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="maintenance-modal-dialog"]')).toBeNull();

    triggerBtn.click();
    fixture.detectChanges();

    component.onMaintenanceTicketCreated({
      id: 777,
      propertyId: 42,
      contractId: 12,
      tenantId: 25,
      assignedStaffId: null,
      category: 'PLUMBING',
      priority: 'HIGH',
      status: 'OPEN',
      title: 'Pipe leak',
      description: 'Leaking pipe under sink.',
      preferredVisitTime: null,
      createdAt: '2026-12-01T10:00:00Z',
      updatedAt: '2026-12-01T10:00:00Z',
    });
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="maintenance-modal-dialog"]')).toBeNull();
    const banner = fixture.nativeElement.querySelector('[data-testid="detail-maintenance-success"]');
    expect(banner).toBeTruthy();
    expect(banner.textContent).toContain('777');
    const viewLink = fixture.nativeElement.querySelector('[data-testid="detail-maintenance-view-link"]');
    expect(viewLink?.getAttribute('href')).toBe('/maintenance');

    const dismissBtn = fixture.nativeElement.querySelector(
      '[data-testid="detail-maintenance-success-dismiss"]',
    ) as HTMLButtonElement;
    expect(dismissBtn).toBeTruthy();
    dismissBtn.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-maintenance-success"]')).toBeNull();
  });

  it('shows Maintenance Tickets modal trigger for managing owner, admin, and RENT tenant (not anonymous, non-managing owner, or SALE tenant), and switches to Form 15 on tenant requestNewTicket', () => {
    expect(fixture.nativeElement.querySelector('[data-testid="detail-view-tickets-btn"]')).toBeNull();

    tokenStorage.saveRole('OWNER');
    tokenStorage.saveToken(createJwt({ sub: '99', roles: ['OWNER'] }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-view-tickets-btn"]')).toBeNull();

    tokenStorage.saveRole('OWNER');
    tokenStorage.saveToken(createJwt({ sub: '10', roles: ['OWNER'] }));
    fixture.detectChanges();
    const ownerBtn = fixture.nativeElement.querySelector(
      '[data-testid="detail-view-tickets-btn"]',
    ) as HTMLButtonElement;
    expect(ownerBtn).toBeTruthy();

    ownerBtn.click();
    fixture.detectChanges();
    const dialog = fixture.nativeElement.querySelector('[data-testid="tickets-modal-dialog"]');
    expect(dialog).toBeTruthy();
    expect(dialog.getAttribute('role')).toBe('dialog');
    expect(dialog.getAttribute('aria-modal')).toBe('true');
    expect(maintenanceServiceSpy.listTickets).toHaveBeenCalledWith(
      expect.objectContaining({ propertyId: 42 }),
    );

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="tickets-modal-dialog"]')).toBeNull();

    tokenStorage.saveRole('ADMIN');
    tokenStorage.saveToken(createJwt({ sub: '50', roles: ['ADMIN'] }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="admin-maintenance-panel"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-view-tickets-btn"]')).toBeTruthy();

    tokenStorage.saveRole('BUYER_TENANT');
    tokenStorage.saveToken(createJwt({ sub: '25', roles: ['BUYER_TENANT'] }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="detail-view-tickets-btn"]')).toBeNull();

    propertyServiceSpy.getProperty.mockReturnValue(of({ ...MOCK_PROPERTY, purpose: 'RENT' }));
    component.ngOnInit();
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('[data-testid="detail-view-tickets-btn"]') as HTMLButtonElement).click();
    fixture.detectChanges();

    const embeddedNewBtn = fixture.nativeElement.querySelector(
      '[data-testid="embedded-new-ticket-btn"] button',
    ) as HTMLButtonElement;
    expect(embeddedNewBtn).toBeTruthy();
    embeddedNewBtn.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="tickets-modal-dialog"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-testid="maintenance-modal-dialog"]')).toBeTruthy();
  });
});
