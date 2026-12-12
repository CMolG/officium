"use client";

// card://JAVA-1385 [temporary]: moved from TaskModal, which React Compiler skips
"use no memo";

import type { BacklogRepository } from "../../lib/backlog/repository";
import type { AgentWork, Assignee, CardDetail } from "../../lib/backlog/types";
import { CardPageNav } from "./CardPageNav";
import { CardPanel } from "./CardPanel";
import { HeaderEpicLink } from "./HeaderEpicLink";
import { useCardPanel } from "./task-modal/use-card-panel";

export interface CardPageBodyProps {
  projectId: string;
  repository: BacklogRepository;
  /** The card page passes it for its top bar; the Theater scene mounts the body without one. */
  boardHref?: string;
  detail: CardDetail;
  assignees: Assignee[];
  agentWork: AgentWork | undefined;
  onChanged: (next: CardDetail) => void;
  onOpenOther: (keyOrId: string) => void;
  onDeleted?: () => void;
}

/** The loaded card on its own page: the same panel and the same write hooks as the modal. */
export function CardPageBody({ projectId, repository, boardHref, detail, assignees, agentWork, onChanged, onOpenOther, onDeleted }: CardPageBodyProps) {
  const panel = useCardPanel({ projectId, repository, detail, allCards: [], onChanged });
  return (
    <>
      {boardHref && (
        <CardPageNav
          boardHref={boardHref}
          epic={<HeaderEpicLink projectId={projectId} detail={detail} cards={panel.linkable} surface="page" onOpenOther={onOpenOther} />}
        />
      )}
      <CardPanel
      projectId={projectId}
      repository={repository}
      detail={detail}
      panel={panel}
      projectAssignees={assignees}
      agentWork={agentWork}
      surface="page"
      onOpenOther={onOpenOther}
      onChanged={onChanged}
      onDeleted={onDeleted}
    />
    </>
  );
}
