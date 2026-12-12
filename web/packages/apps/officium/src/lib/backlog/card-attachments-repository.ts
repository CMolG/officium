import type { Attachment, CardDetail } from "./types";

/** A card's files (JAVA-3090). Split from `BacklogRepository` so that file keeps its architecture ceiling. */
export interface CardAttachmentsRepository {
  /**
   * JAVA-3090: a card's files live on Officium's server. Uploading sends the bytes, and the server
   * reduces an image to the lightest file an AI can still read. Refusals throw an `ApiError`:
   * `attachment_too_large`, `unsupported_image`, `unsupported_attachment_type`, `image_malformed`,
   * `image_too_many_pixels`, `image_busy`, `storage_quota_exceeded`. A machine-era file (JDB-242,
   * `stored` false) opens only from its machine. `onProgress` is 0..100.
   */
  uploadAttachment(
    projectId: string,
    cardId: string,
    file: File,
    onProgress?: (percent: number) => void,
  ): Promise<CardDetail>;
  openAttachment(
    projectId: string,
    cardId: string,
    attachment: Attachment,
    onProgress?: (percent: number) => void,
  ): Promise<Blob>;
  /** Where a kept file is read from, to draw a thumbnail; null for a machine-era file. No request is made. */
  attachmentUrl(projectId: string, cardId: string, attachment: Attachment): string | null;
  deleteAttachment(projectId: string, cardId: string, attachmentId: string): Promise<CardDetail>;
}
