import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import {
  Building,
  CreatedUser,
  Page,
  Role,
  Room,
  SimulatorOutcome,
  Student,
  StudentInput,
  UserSummary,
} from './models';

/** Số hồ sơ tối đa nạp một lần (giới hạn của API); nhiều hơn thì dùng ô tìm kiếm. */
export const STUDENT_FETCH_SIZE = 100;

export interface UserChange {
  disabled?: boolean;
  resetPassword?: boolean;
  role?: Role;
}

/** API quản trị hồ sơ sinh viên và tài khoản. */
@Injectable({ providedIn: 'root' })
export class AdminApi {
  private readonly http = inject(HttpClient);

  get<T>(url: string): Promise<T> {
    return firstValueFrom(this.http.get<T>(url));
  }

  list<T>(url: string): Promise<T[]> {
    return this.get<T[]>(url);
  }

  post(url: string, body: unknown): Promise<unknown> {
    return firstValueFrom(this.http.post(url, body));
  }

  put(url: string, body: unknown): Promise<unknown> {
    return firstValueFrom(this.http.put(url, body));
  }

  delete(url: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(url));
  }

  photo(url: string): Promise<Blob> {
    return firstValueFrom(this.http.get(url, { responseType: 'blob' }));
  }

  savePhoto(studentId: number, photo: Blob): Promise<unknown> {
    const headers = { 'Content-Type': 'image/jpeg' };
    return firstValueFrom(this.http.put(`/api/students/${studentId}/photo`, photo, { headers }));
  }

  /** Ghi ảnh đã thu nhỏ xuống chip của thẻ đang nằm trên đầu đọc. */
  writeCardPhoto(cardId: string, chipPhoto: Blob): Promise<SimulatorOutcome> {
    const headers = { 'Content-Type': 'image/jpeg' };
    const url = `/api/reader/cards/${cardId}/photo`;
    return firstValueFrom(this.http.post<SimulatorOutcome>(url, chipPhoto, { headers }));
  }

  transactionReport(from: string, to: string): Promise<Blob> {
    const params = new HttpParams().set('from', from).set('to', to).set('format', 'xlsx');
    return firstValueFrom(this.http.get('/api/reports/transactions', { params, responseType: 'blob' }));
  }

  students(query = ''): Promise<Page<Student>> {
    const params = new HttpParams().set('q', query).set('size', STUDENT_FETCH_SIZE);
    return firstValueFrom(this.http.get<Page<Student>>('/api/students', { params }));
  }

  student(id: number | string): Promise<Student> {
    return firstValueFrom(this.http.get<Student>(`/api/students/${encodeURIComponent(id)}`));
  }

  saveStudent(input: StudentInput, id?: number): Promise<Student> {
    const request =
      id === undefined
        ? this.http.post<Student>('/api/students', input)
        : this.http.put<Student>(`/api/students/${id}`, input);
    return firstValueFrom(request);
  }

  buildings(): Promise<Building[]> {
    return firstValueFrom(this.http.get<Building[]>('/api/buildings'));
  }

  rooms(): Promise<Room[]> {
    return firstValueFrom(this.http.get<Room[]>('/api/rooms'));
  }

  /** Thêm (không có id) hoặc sửa một mục danh mục như tòa, phòng. */
  saveCatalog(source: string, body: Record<string, unknown>, id?: number): Promise<unknown> {
    const request = id === undefined ? this.http.post(source, body) : this.http.put(`${source}/${id}`, body);
    return firstValueFrom(request);
  }

  users(studentId?: number): Promise<UserSummary[]> {
    const params = studentId === undefined ? new HttpParams() : new HttpParams().set('studentId', studentId);
    return firstValueFrom(this.http.get<UserSummary[]>('/api/users', { params }));
  }

  createUser(username: string, role: Role, studentId: number | null): Promise<CreatedUser> {
    return firstValueFrom(this.http.post<CreatedUser>('/api/users', { username, role, studentId }));
  }

  updateUser(id: number, change: UserChange): Promise<CreatedUser> {
    return firstValueFrom(this.http.patch<CreatedUser>(`/api/users/${id}`, change));
  }
}
