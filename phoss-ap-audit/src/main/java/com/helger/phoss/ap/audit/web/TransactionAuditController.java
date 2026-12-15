/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.phoss.ap.audit.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.phoss.ap.api.IInboundTransactionManager;
import com.helger.phoss.ap.api.IOutboundTransactionManager;
import com.helger.phoss.ap.api.model.IInboundTransaction;
import com.helger.phoss.ap.api.model.IOutboundTransaction;
import com.helger.phoss.ap.audit.ITransactionAuditManager;
import com.helger.phoss.ap.audit.dto.TimelineEventItem;
import com.helger.phoss.ap.audit.dto.TransactionTimelineResponse;
import com.helger.phoss.ap.audit.model.ITransactionAuditItem;
import com.helger.phoss.ap.db.APJdbcMetaManager;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Standalone REST controller exposing transaction lifecycle timeline and replay summary endpoints.
 * Automatically registered via {@link com.helger.phoss.ap.audit.config.AuditAutoConfiguration}
 * without modifying base {@code phoss-ap-webapp} controllers.
 *
 * @author Philip Helger
 */
@RestController
@RequestMapping ("/api/ops")
@Tag (name = "Operations",
      description = "Operational APIs for transaction lifecycle timeline and audit history.")
@SecurityRequirement (name = "ApiToken")
public class TransactionAuditController
{
  private final ITransactionAuditManager m_aAuditMgr;

  public TransactionAuditController (@NonNull final ITransactionAuditManager aAuditMgr)
  {
    ValueEnforcer.notNull (aAuditMgr, "AuditMgr");
    m_aAuditMgr = aAuditMgr;
  }

  /**
   * Get map of replayed inbound transactions and their replay counts.
   *
   * @return Map of SBDH instance ID to replay count.
   */
  @GetMapping ("/inbound/replayed-summary")
  @Operation (summary = "Get map of replayed inbound transactions and their replay counts",
              description = "Returns a map of SBDH Instance ID to replay count for all inbound transactions that have been replayed.")
  @ApiResponses ({ @ApiResponse (responseCode = "200", description = "Summary returned") })
  public ResponseEntity <Map <String, Integer>> getInboundReplayedSummary ()
  {
    final ICommonsMap <String, Integer> aCounts = m_aAuditMgr.getReplayCountsBySbdhInstanceID ();
    return ResponseEntity.ok (aCounts != null ? new HashMap <> (aCounts) : Collections.emptyMap ());
  }

  /**
   * Get the full lifecycle and audit timeline for an inbound transaction.
   *
   * @param sbdhInstanceID
   *        The SBDH Instance ID of the transaction.
   * @return 200 with the timeline, or 404 if not found.
   */
  @GetMapping ("/inbound/{sbdhInstanceID}/timeline")
  @Operation (summary = "Get inbound transaction timeline",
              description = "Returns the chronological lifecycle status transitions and operator audit history for an inbound transaction.")
  @ApiResponses ({ @ApiResponse (responseCode = "200", description = "Timeline returned"),
                   @ApiResponse (responseCode = "404", description = "Transaction not found", content = @Content) })
  public ResponseEntity <TransactionTimelineResponse> getInboundTimeline (@Parameter (description = "SBDH Instance ID",
                                                                                      required = true) @PathVariable ("sbdhInstanceID") final String sbdhInstanceID)
  {
    final IInboundTransactionManager aTxMgr = APJdbcMetaManager.getInboundTransactionMgr ();
    final IInboundTransaction aTx = aTxMgr.getBySbdhInstanceIDIncludingArchive (sbdhInstanceID);
    final ICommonsList <ITransactionAuditItem> aAuditItems = m_aAuditMgr.getTimelineBySbdhInstanceID (sbdhInstanceID);

    if (aTx == null && (aAuditItems == null || aAuditItems.isEmpty ()))
      return ResponseEntity.notFound ().build ();

    final List <TimelineEventItem> aEvents = new ArrayList <> ();
    if (aAuditItems != null)
      for (final ITransactionAuditItem aItem : aAuditItems)
        aEvents.add (new TimelineEventItem (aItem));

    return ResponseEntity.ok (new TransactionTimelineResponse (sbdhInstanceID, "INBOUND", aEvents));
  }

  /**
   * Get the full lifecycle and audit timeline for an outbound transaction.
   *
   * @param sbdhInstanceID
   *        The SBDH Instance ID of the transaction.
   * @return 200 with the timeline, or 404 if not found.
   */
  @GetMapping ("/outbound/{sbdhInstanceID}/timeline")
  @Operation (summary = "Get outbound transaction timeline",
              description = "Returns the chronological lifecycle status transitions and operator audit history for an outbound transaction.")
  @ApiResponses ({ @ApiResponse (responseCode = "200", description = "Timeline returned"),
                   @ApiResponse (responseCode = "404", description = "Transaction not found", content = @Content) })
  public ResponseEntity <TransactionTimelineResponse> getOutboundTimeline (@Parameter (description = "SBDH Instance ID",
                                                                                       required = true) @PathVariable ("sbdhInstanceID") final String sbdhInstanceID)
  {
    final IOutboundTransactionManager aTxMgr = APJdbcMetaManager.getOutboundTransactionMgr ();
    final IOutboundTransaction aTx = aTxMgr.getBySbdhInstanceIDIncludingArchive (sbdhInstanceID);
    final ICommonsList <ITransactionAuditItem> aAuditItems = m_aAuditMgr.getTimelineBySbdhInstanceID (sbdhInstanceID);

    if (aTx == null && (aAuditItems == null || aAuditItems.isEmpty ()))
      return ResponseEntity.notFound ().build ();

    final List <TimelineEventItem> aEvents = new ArrayList <> ();
    if (aAuditItems != null)
      for (final ITransactionAuditItem aItem : aAuditItems)
        aEvents.add (new TimelineEventItem (aItem));

    return ResponseEntity.ok (new TransactionTimelineResponse (sbdhInstanceID, "OUTBOUND", aEvents));
  }
}
