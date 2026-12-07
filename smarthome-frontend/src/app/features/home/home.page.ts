import { Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize } from 'rxjs';
import { ApiService } from '../../core/api/api.service';
import { AuthService } from '../auth/auth.service';
import { Alert, AdminUser, DashboardSummary, Device, Forecast, Reading, User } from '../../shared/models';

type Section = 'overview' | 'devices' | 'history' | 'alerts' | 'insights' | 'profile' | 'admin';

interface DailyTotal {
  date: string;
  kwh: number;
}

@Component({
  selector: 'app-home',
  standalone: false,
  templateUrl: './home.page.html',
  styleUrls: ['./home.page.scss'],
})
export class HomePage implements OnInit {
  section: Section = 'overview';
  user: User | null;
  summary: DashboardSummary | null = null;
  devices: Device[] = [];
  readings: Reading[] = [];
  alerts: Alert[] = [];
  adminUsers: AdminUser[] = [];
  forecast: Forecast | null = null;
  dailyTotals: DailyTotal[] = [];
  historyDailyTotals: DailyTotal[] = [];
  demoDailyTotals: DailyTotal[] = [];
  demoObservationCount = 0;
  demoLoading = true;
  demoError = '';
  errorMessage = '';
  successMessage = '';
  saving = false;
  loadingDevices = false;
  loadingHistory = false;
  historyDays = 30;

  deviceName = '';
  deviceType = 'Autre';
  deviceTypeManuallySelected = false;
  deviceLocation = '';
  readingDeviceId: number | null = null;
  readingValue = 0;
  profileFirstname = '';
  profileLastname = '';
  profileEmail = '';
  currentPassword = '';
  newPassword = '';
  confirmNewPassword = '';

  constructor(private readonly api: ApiService, readonly auth: AuthService) {
    this.user = auth.user;
  }

  ngOnInit(): void {
    this.refresh();
    this.loadHouse1Demo();
  }

  get maxDailyKwh(): number {
    return Math.max(1, ...this.dailyTotals.map(item => item.kwh));
  }

  get maxHistoryDailyKwh(): number {
    return Math.max(1, ...this.historyDailyTotals.map(item => item.kwh));
  }

  get maxDemoDailyKwh(): number {
    return Math.max(1, ...this.demoDailyTotals.map(item => item.kwh));
  }

  get demoAverageKwh(): number {
    return this.demoDailyTotals.length
      ? this.demoDailyTotals.reduce((total, item) => total + item.kwh, 0) / this.demoDailyTotals.length
      : 0;
  }

  get maxForecastKwh(): number {
    return Math.max(1, ...(this.forecast?.forecast.map(point => point.kwh) ?? []));
  }

  refresh(): void {
    this.errorMessage = '';
    this.api.getDashboard().subscribe({
      next: value => { this.summary = value; },
      error: error => this.showError(error),
    });
    this.refreshDevices();
    this.refreshHistory();
    this.api.getAlerts().subscribe({
      next: value => { this.alerts = value; },
      error: error => this.showError(error),
    });
    this.api.getProfile().subscribe({
      next: value => this.setProfile(value),
      error: error => this.showError(error),
    });
  }

  navigate(section: Section): void {
    this.section = section;
    this.errorMessage = '';
    if (section === 'devices') this.refreshDevices();
    if (section === 'admin' && this.user?.role === 'ADMIN') {
      this.api.getUsers().subscribe({
        next: users => { this.adminUsers = users; },
        error: error => this.showError(error),
      });
    }
  }

  refreshDevices(): void {
    this.loadingDevices = true;
    this.api.getDevices().pipe(finalize(() => { this.loadingDevices = false; })).subscribe({
      next: value => {
        this.devices = value;
        if (!value.some(device => device.id === this.readingDeviceId)) {
          this.readingDeviceId = value[0]?.id ?? null;
        }
      },
      error: error => this.showError(error),
    });
  }

  refreshHistory(): void {
    this.loadingHistory = true;
    this.api.getHistory(this.historyDays).pipe(finalize(() => { this.loadingHistory = false; })).subscribe({
      next: value => {
        this.readings = value;
        this.buildDailyTotals(value);
      },
      error: error => this.showError(error),
    });
  }

  onHistoryPeriodChange(event: CustomEvent<{ value?: string | number }>): void {
    const value = Number(event.detail.value);
    if ([7, 30, 90, 365].includes(value) && value !== this.historyDays) {
      this.historyDays = value;
      this.refreshHistory();
    }
  }

  get historyTotalKwh(): number {
    return this.readings.reduce((total, reading) => total + reading.consumptionKwh, 0);
  }

  onSectionChange(event: CustomEvent<{ value?: string | number }>): void {
    const value = event.detail.value;
    if (typeof value === 'string' && (value === 'overview' || value === 'devices' || value === 'history'
      || value === 'alerts' || value === 'insights' || value === 'profile' || value === 'admin')) {
      this.navigate(value);
      if (value === 'history') this.refreshHistory();
    }
  }

  onRoleChange(user: AdminUser, event: CustomEvent<{ value?: string }>): void {
    const value = event.detail.value;
    if (value === 'USER' || value === 'ADMIN') this.changeRole(user, value);
  }

  suggestDeviceType(event: CustomEvent<{ value?: string | null }>): void {
    if (this.deviceTypeManuallySelected) return;

    const name = (event.detail.value ?? '')
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, ' ')
      .trim();

    const categories: [string, string[]][] = [
      ['Électroménager', [
        'refrigerateur', 'frigo', 'congelateur', 'lave linge', 'machine a laver',
        'lave vaisselle', 'seche linge', 'four', 'micro onde', 'aspirateur',
        'cafetiere', 'bouilloire', 'grille pain', 'blender', 'mixeur',
        'robot cuisine', 'plaque cuisson', 'table cuisson', 'hotte',
      ]],
      ['Éclairage', [
        'lampe', 'ampoule', 'luminaire', 'eclairage', 'lumiere', 'spot',
        'plafonnier', 'lustre', 'neon', 'guirlande lumineuse', 'applique',
        'projecteur', 'bande lumineuse', 'led',
      ]],
      ['Chauffage', [
        'chauffage', 'radiateur', 'chaudiere', 'climatiseur', 'climatisation',
        'clim', 'thermostat', 'pompe a chaleur', 'poele', 'convecteur',
        'chauffe eau', 'seche serviette', 'plancher chauffant',
      ]],
    ];

    this.deviceType = categories.find(([, keywords]) =>
      keywords.some(keyword => name.includes(keyword)))?.[0] ?? 'Autre';
  }

  onDeviceTypeChange(): void {
    this.deviceTypeManuallySelected = true;
  }

  addDevice(): void {
    if (!this.deviceName.trim() || this.saving) return;
    this.saving = true;
    this.api.addDevice({
      name: this.deviceName.trim(),
      type: this.deviceType,
      location: this.deviceLocation.trim() || null,
      active: true,
    }).pipe(finalize(() => { this.saving = false; })).subscribe({
      next: () => {
        this.deviceName = '';
        this.deviceType = 'Autre';
        this.deviceTypeManuallySelected = false;
        this.deviceLocation = '';
        this.refresh();
      },
      error: error => this.showError(error),
    });
  }

  toggleDevice(device: Device): void {
    this.api.updateDevice({ ...device, active: !device.active }).subscribe({
      next: updated => {
        this.devices = this.devices.map(item => item.id === updated.id ? updated : item);
        this.refreshSummary();
      },
      error: error => this.showError(error),
    });
  }

  deleteDevice(device: Device): void {
    this.api.deleteDevice(device.id).subscribe({
      next: () => this.refresh(),
      error: error => this.showError(error),
    });
  }

  addReading(): void {
    if (this.readingDeviceId === null || this.readingValue < 0 || this.saving) return;
    this.saving = true;
    this.api.addReading(this.readingDeviceId, this.readingValue)
      .pipe(finalize(() => { this.saving = false; })).subscribe({
      next: () => {
        this.readingValue = 0;
        this.refresh();
      },
      error: error => this.showError(error),
    });
  }

  acknowledge(alert: Alert): void {
    this.api.acknowledgeAlert(alert.id).subscribe({
      next: updated => {
        this.alerts = this.alerts.map(item => item.id === updated.id ? updated : item);
        this.refreshSummary();
      },
      error: error => this.showError(error),
    });
  }

  runForecast(): void {
    this.saving = true;
    this.errorMessage = '';
    this.api.getForecast().pipe(finalize(() => { this.saving = false; })).subscribe({
      next: result => { this.forecast = result; },
      error: error => this.showError(error),
    });
  }

  saveProfile(): void {
    this.errorMessage = '';
    this.successMessage = '';
    this.saving = true;
    this.api.updateProfile({
      firstname: this.profileFirstname,
      lastname: this.profileLastname,
      email: this.profileEmail,
    }).pipe(finalize(() => { this.saving = false; })).subscribe({
      next: response => {
        this.auth.save(response);
        this.user = response.user;
        this.successMessage = 'Profil mis à jour.';
      },
      error: error => this.showError(error),
    });
  }

  changePassword(): void {
    this.errorMessage = '';
    this.successMessage = '';
    if (this.newPassword !== this.confirmNewPassword) {
      this.errorMessage = 'La confirmation ne correspond pas au nouveau mot de passe.';
      return;
    }
    if (this.saving) return;

    this.saving = true;
    this.api.changePassword(this.currentPassword, this.newPassword)
      .pipe(finalize(() => { this.saving = false; })).subscribe({
        next: () => {
          this.currentPassword = '';
          this.newPassword = '';
          this.confirmNewPassword = '';
          this.successMessage = 'Mot de passe modifié avec succès.';
        },
        error: error => this.showError(error),
      });
  }

  changeRole(user: AdminUser, role: User['role']): void {
    this.api.setUserRole(user.id, role).subscribe({
      next: updated => {
        this.adminUsers = this.adminUsers.map(item => item.id === updated.id ? updated : item);
      },
      error: error => this.showError(error),
    });
  }

  removeUser(user: AdminUser): void {
    this.api.deleteUser(user.id).subscribe({
      next: () => { this.adminUsers = this.adminUsers.filter(item => item.id !== user.id); },
      error: error => this.showError(error),
    });
  }

  barWidth(kwh: number): number {
    return Math.max(2, Math.round((kwh / this.maxDailyKwh) * 100));
  }

  historyBarWidth(kwh: number): number {
    return Math.max(2, Math.round((kwh / this.maxHistoryDailyKwh) * 100));
  }

  demoBarWidth(kwh: number): number {
    return Math.max(2, Math.round((kwh / this.maxDemoDailyKwh) * 100));
  }

  forecastBarWidth(kwh: number): number {
    return Math.max(2, Math.round((kwh / this.maxForecastKwh) * 100));
  }

  private refreshSummary(): void {
    this.api.getDashboard().subscribe({
      next: value => { this.summary = value; },
      error: error => this.showError(error),
    });
  }

  private setProfile(user: User): void {
    this.user = user;
    this.profileFirstname = user.firstname;
    this.profileLastname = user.lastname;
    this.profileEmail = user.email;
    this.auth.save({ token: this.auth.token ?? '', user });
  }

  private buildDailyTotals(readings: Reading[]): void {
    const totals = new Map<string, number>();
    readings.forEach(reading => {
      const day = reading.recordedAt.slice(0, 10);
      totals.set(day, (totals.get(day) ?? 0) + reading.consumptionKwh);
    });
    this.historyDailyTotals = Array.from(totals, ([date, kwh]) => ({ date, kwh }))
      .sort((a, b) => a.date.localeCompare(b.date));
    this.dailyTotals = this.historyDailyTotals.slice(-14);
  }

  private loadHouse1Demo(): void {
    this.api.getHouse1DemoCsv().pipe(finalize(() => { this.demoLoading = false; })).subscribe({
      next: csv => {
        try {
          const observations = this.parseHouse1DemoCsv(csv);
          this.demoObservationCount = observations.length;
          this.demoDailyTotals = observations.slice(-14);
        } catch (error) {
          this.demoError = error instanceof Error
            ? `Impossible de lire les données de démonstration : ${error.message}`
            : 'Le fichier de démonstration est invalide.';
        }
      },
      error: () => {
        this.demoError = 'Impossible de charger les données de démonstration House 1.';
      },
    });
  }

  private parseHouse1DemoCsv(csv: string): DailyTotal[] {
    const [header, ...rows] = csv.trim().split(/\r?\n/);
    const columns = header?.split(',') ?? [];
    const dateIndex = columns.indexOf('date');
    const kwhIndex = columns.indexOf('kwh');
    if (dateIndex < 0 || kwhIndex < 0) {
      throw new Error('les colonnes date et kwh sont requises.');
    }

    const observations = rows.map((row, index) => {
      const values = row.split(',');
      const date = values[dateIndex]?.trim() ?? '';
      const kwh = Number(values[kwhIndex]);
      const parsedDate = new Date(`${date}T00:00:00Z`);
      if (!/^\d{4}-\d{2}-\d{2}$/.test(date)
        || !Number.isFinite(parsedDate.getTime())
        || parsedDate.toISOString().slice(0, 10) !== date
        || !Number.isFinite(kwh)
        || kwh < 0) {
        throw new Error(`ligne ${index + 2} invalide.`);
      }
      return { date, kwh };
    });
    if (!observations.length) {
      throw new Error('aucune journée de consommation trouvée.');
    }
    return observations.sort((a, b) => a.date.localeCompare(b.date));
  }

  private showError(error: HttpErrorResponse): void {
    this.errorMessage = error.status === 0
      ? 'Le serveur est injoignable. Vérifiez les services API et base de données.'
      : error.status === 401
        ? 'Votre session a expiré. Reconnectez-vous.'
        : error.error?.detail ?? 'Une erreur est survenue lors de la requête.';
    if (error.status === 401) this.auth.logout();
  }
}
