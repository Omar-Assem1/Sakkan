import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { LeadService } from './lead.service';

describe('LeadService', () => {
  let service: LeadService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(LeadService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('records a WhatsApp lead for the selected listing', () => {
    const response = { leadId: 81, whatsappUrl: 'https://wa.me/201001234567?text=Hello' };
    service.recordWhatsAppLead(42).subscribe((lead) => expect(lead).toEqual(response));

    const request = http.expectOne('/api/leads');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ propertyId: 42 });
    request.flush(response);
  });
});
