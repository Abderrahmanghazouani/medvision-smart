import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../../core/config/api.config';
import { Modele, Segmentation, StatsSegmentation } from './segmentation.models';

/** Appels à /api/v1/segmentations (segmentation-service, via la Gateway). */
@Injectable({ providedIn: 'root' })
export class SegmentationService {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(API_BASE_URL)}/segmentations`;

  /**
   * Lance une segmentation. L'appel est SYNCHRONE côté serveur : segmentation-service récupère l'image
   * (gRPC), appelle ai-inference (REST), stocke le masque, puis répond. Comptez quelques secondes.
   */
  lancer(examId: string, modele: Modele): Observable<Segmentation> {
    return this.http.post<Segmentation>(this.url, { examId, modele });
  }

  parExamen(examId: string): Observable<Segmentation[]> {
    return this.http.get<Segmentation[]>(this.url, { params: new HttpParams().set('examId', examId) });
  }

  /** Statistiques globales pour le tableau de bord (nombre, latence moyenne par modèle, Dice moyen). */
  stats(): Observable<StatsSegmentation> {
    return this.http.get<StatsSegmentation>(`${this.url}/stats`);
  }

  /** Masque PNG (blanc = lésion), récupéré en Blob pour envoyer le JWT. */
  masque(id: string): Observable<Blob> {
    return this.http.get(`${this.url}/${id}/mask`, { responseType: 'blob' });
  }
}
