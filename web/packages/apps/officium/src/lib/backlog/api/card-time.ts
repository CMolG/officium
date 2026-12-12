import { ApiError } from "../api-error";
import { downloadFromMachine } from "../file-transfer";
import type { StorageUsage } from "../storage-usage";
import type { Attachment, CardDetail, MachineStatus, Timesheet, WriteResult } from "../types";
import { ApiCardThread } from "./card-thread";

export class ApiCardTime extends ApiCardThread {
  async logTime(
    projectId: string,
    cardId: string,
    input: { expectedVersion: number; date: string; hours: number; who: string; note?: string },
  ): Promise<WriteResult<CardDetail>> {
    try {
      await this.request(`/projects/${projectId}/cards/${cardId}/time`, { method: "POST", body: JSON.stringify(input) });
    } catch (err) {
      if (err instanceof ApiError && err.status === 409 && err.code === "version_conflict") {
        const body = err.body as { message: string; current: unknown };
        return { error: "version_conflict", message: body.message, current: body.current as CardDetail };
      }
      throw err;
    }
    return this.getCard(projectId, cardId);
  }

  async deleteTimeEntry(
    projectId: string,
    cardId: string,
    entryId: string,
    expectedVersion: number,
  ): Promise<WriteResult<CardDetail>> {
    try {
      await this.request(`/projects/${projectId}/cards/${cardId}/time/${entryId}`, {
        method: "DELETE",
        body: JSON.stringify({ expectedVersion }),
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 409 && err.code === "version_conflict") {
        const body = err.body as { message: string; current: unknown };
        return { error: "version_conflict", message: body.message, current: body.current as CardDetail };
      }
      throw err;
    }
    return this.getCard(projectId, cardId);
  }

  async getTimesheet(projectId: string, from: string, to: string): Promise<Timesheet> {
    return this.request<Timesheet>(`/projects/${projectId}/timesheet?from=${from}&to=${to}`);
  }

  // ---- attachments (JAVA-3090: kept on Officium's server; JDB-242's files open from the machine) ----

  private attachmentsPath(projectId: string, cardId: string): string {
    return `/projects/${projectId}/cards/${encodeURIComponent(cardId)}/attachments`;
  }

  async uploadAttachment(
    projectId: string,
    cardId: string,
    file: File,
    onProgress?: (percent: number) => void,
  ): Promise<CardDetail> {
    await this.request(`${this.attachmentsPath(projectId, cardId)}?name=${encodeURIComponent(file.name)}`, {
      method: "POST",
      headers: { "Content-Type": file.type || "application/octet-stream" },
      body: file,
    });
    onProgress?.(100);
    return this.getCard(projectId, cardId);
  }

  async openAttachment(
    projectId: string,
    cardId: string,
    attachment: Attachment,
    onProgress?: (percent: number) => void,
  ): Promise<Blob> {
    if (!attachment.stored) return downloadFromMachine(this.base, projectId, cardId, attachment, onProgress);
    const { blob } = await this.download(`${this.attachmentsPath(projectId, cardId)}/${attachment.id}`);
    return blob;
  }

  attachmentUrl(projectId: string, cardId: string, attachment: Attachment): string | null {
    return attachment.stored ? `${this.base}${this.attachmentsPath(projectId, cardId)}/${attachment.id}` : null;
  }

  async getMachine(projectId: string): Promise<MachineStatus> {
    return this.request<MachineStatus>(`/projects/${projectId}/machine`);
  }

  async getUsage(): Promise<StorageUsage> {
    return this.request<StorageUsage>("/usage");
  }

  async deleteAttachment(projectId: string, cardId: string, attachmentId: string): Promise<CardDetail> {
    await this.request<void>(`/projects/${projectId}/cards/${cardId}/attachments/${attachmentId}`, {
      method: "DELETE",
    });
    return this.getCard(projectId, cardId);
  }
}
