export type Role = 'SUPER_ADMIN' | 'CLUB_ADMIN' | 'STUDENT';

export type EventCategory = 'TECHNICAL' | 'CULTURAL' | 'SPORTS' | 'WORKSHOP' | 'SEMINAR' | 'OTHER';

export type EventStatus = 'DRAFT' | 'PUBLISHED' | 'CANCELLED' | 'COMPLETED';

export type RegistrationStatus = 'REGISTERED' | 'CANCELLED';

export type CertificateStatus = 'ISSUED' | 'REVOKED';

export type AttendanceMethod = 'QR' | 'MANUAL';

export interface ClubMembership {
  clubId: number;
  clubName: string;
  memberRole: 'ADMIN' | 'MEMBER';
}

export interface UserDto {
  id: number;
  name: string;
  email: string;
  role: Role;
  rollNumber: string | null;
  department: string | null;
  yearOfStudy: number | null;
  active: boolean;
  clubs: ClubMembership[];
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
  rollNumber: string;
  department: string;
  yearOfStudy: number;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserDto;
}

export interface ClubDto {
  id: number;
  name: string;
  description: string | null;
  active: boolean;
}

export interface VenueDto {
  id: number;
  name: string;
  building: string | null;
  capacity: number;
  description: string | null;
  active: boolean;
}

export interface EventClubSummary {
  id: number;
  name: string;
}

export interface EventDto {
  id: number;
  club: EventClubSummary;
  title: string;
  description: string | null;
  category: EventCategory;
  venue: VenueDto;
  startTime: string;
  endTime: string;
  registrationDeadline: string;
  capacity: number;
  registeredCount: number;
  status: EventStatus;
  createdAt: string;
  updatedAt: string;
  myRegistrationStatus: RegistrationStatus | null;
  registrationOpen: boolean;
}

export interface RegistrationEventSummary {
  id: number;
  title: string;
  startTime: string;
  endTime: string;
  status: EventStatus;
}

export interface RegistrationUserSummary {
  id: number;
  name: string;
  rollNumber: string | null;
  department: string | null;
  yearOfStudy: number | null;
}

export interface RegistrationDto {
  id: number;
  event: RegistrationEventSummary;
  user: RegistrationUserSummary;
  status: RegistrationStatus;
  registeredAt: string;
}

export interface AttendanceUserSummary {
  id: number;
  name: string;
  rollNumber: string | null;
  department: string | null;
  yearOfStudy: number | null;
}

export interface AttendanceDto {
  id: number;
  eventId: number;
  user: AttendanceUserSummary;
  markedAt: string;
  method: AttendanceMethod;
}

export interface CertificateUserSummary {
  id: number;
  name: string;
  rollNumber: string | null;
}

export interface CertificateDto {
  id: number;
  eventId: number;
  eventTitle: string;
  clubName: string;
  certificateCode: string;
  status: CertificateStatus;
  issuedAt: string;
  user: CertificateUserSummary;
}

export interface VerifyCertificateResponse {
  valid: boolean;
  status: CertificateStatus | null;
  holderName: string | null;
  eventTitle: string | null;
  clubName: string | null;
  eventDate: string | null;
  issuedAt: string | null;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ApiFieldError {
  field: string;
  message: string;
}

export interface ApiErrorBody {
  timestamp?: string;
  status?: number;
  error?: string;
  code?: string;
  message?: string;
  path?: string;
  fieldErrors?: ApiFieldError[];
}

export interface EventListParams {
  q?: string;
  clubId?: number;
  category?: EventCategory;
  venueId?: number;
  from?: string;
  to?: string;
  upcoming?: boolean;
  page: number;
  size: number;
  sort?: string;
}
