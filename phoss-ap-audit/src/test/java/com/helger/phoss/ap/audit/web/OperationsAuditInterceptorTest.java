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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

import com.helger.phoss.ap.api.IInboundTransactionManager;
import com.helger.phoss.ap.api.IOutboundTransactionManager;
import com.helger.phoss.ap.api.codelist.EInboundStatus;
import com.helger.phoss.ap.api.codelist.EOutboundStatus;
import com.helger.phoss.ap.api.model.IInboundTransaction;
import com.helger.phoss.ap.api.model.IOutboundTransaction;
import com.helger.phoss.ap.audit.ITransactionAuditManager;
import com.helger.phoss.ap.db.APJdbcMetaManager;

/**
 * Unit tests for {@link OperationsAuditInterceptor}.
 */
final class OperationsAuditInterceptorTest
{
  @Test
  void testReplayInboundWithAuditUser ()
  {
    try (final MockedStatic <APJdbcMetaManager> aMockJdbc = mockStatic (APJdbcMetaManager.class))
    {
      final IInboundTransactionManager aTxMgr = mock (IInboundTransactionManager.class);
      final IInboundTransaction aTx = mock (IInboundTransaction.class);
      when (aTx.getID ()).thenReturn ("tx-id-999");
      when (aTx.getStatus ()).thenReturn (EInboundStatus.FORWARDED);
      when (Integer.valueOf (aTx.getAttemptCount ())).thenReturn (Integer.valueOf (1));
      when (aTxMgr.getBySbdhInstanceID ("tx-123")).thenReturn (aTx);
      aMockJdbc.when (APJdbcMetaManager::getInboundTransactionMgr).thenReturn (aTxMgr);

      final ITransactionAuditManager aAuditMgr = mock (ITransactionAuditManager.class);
      final OperationsAuditInterceptor aInterceptor = new OperationsAuditInterceptor (aAuditMgr);

      final MockHttpServletRequest aReq = new MockHttpServletRequest ("POST", "/api/ops/inbound/tx-123/replay");
      aReq.setAttribute (HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of ("sbdhInstanceID", "tx-123"));
      aReq.addHeader (OperationsAuditInterceptor.HEADER_AUDIT_USER, "operator_alice");

      final MockHttpServletResponse aResp = new MockHttpServletResponse ();
      aResp.setStatus (200);

      aInterceptor.preHandle (aReq, aResp, new Object ());
      aInterceptor.afterCompletion (aReq, aResp, new Object (), null);

      verify (aAuditMgr).recordAudit ("tx-id-999",
                                      "tx-123",
                                      "INBOUND",
                                      "OPERATOR_ACTION",
                                      "REPLAY_INBOUND",
                                      "forwarded",
                                      null,
                                      Integer.valueOf (1),
                                      "operator_alice",
                                      "Manual operator replay initiated");
    }
  }

  @Test
  void testReverifyAndForwardInboundWithAuditUser ()
  {
    try (final MockedStatic <APJdbcMetaManager> aMockJdbc = mockStatic (APJdbcMetaManager.class))
    {
      final IInboundTransactionManager aTxMgr = mock (IInboundTransactionManager.class);
      final IInboundTransaction aTx = mock (IInboundTransaction.class);
      when (aTx.getID ()).thenReturn ("tx-id-deferred");
      when (aTx.getStatus ()).thenReturn (EInboundStatus.VERIFICATION_DEFERRED);
      when (Integer.valueOf (aTx.getAttemptCount ())).thenReturn (Integer.valueOf (0));
      when (aTxMgr.getBySbdhInstanceID ("tx-deferred")).thenReturn (aTx);
      aMockJdbc.when (APJdbcMetaManager::getInboundTransactionMgr).thenReturn (aTxMgr);

      final ITransactionAuditManager aAuditMgr = mock (ITransactionAuditManager.class);
      final OperationsAuditInterceptor aInterceptor = new OperationsAuditInterceptor (aAuditMgr);

      final MockHttpServletRequest aReq = new MockHttpServletRequest ("POST",
                                                                      "/api/ops/inbound/tx-deferred/reverify-and-forward");
      aReq.setAttribute (HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of ("sbdhInstanceID", "tx-deferred"));
      aReq.addHeader (OperationsAuditInterceptor.HEADER_AUDIT_USER, "irap_auditor_42");

      final MockHttpServletResponse aResp = new MockHttpServletResponse ();
      aResp.setStatus (200);

      aInterceptor.preHandle (aReq, aResp, new Object ());
      aInterceptor.afterCompletion (aReq, aResp, new Object (), null);

      verify (aAuditMgr).recordAudit ("tx-id-deferred",
                                      "tx-deferred",
                                      "INBOUND",
                                      "OPERATOR_ACTION",
                                      "REVERIFY_AND_FORWARD_INBOUND",
                                      "verification_deferred",
                                      null,
                                      Integer.valueOf (0),
                                      "irap_auditor_42",
                                      "Manual operator reverify and forward initiated");
    }
  }

  @Test
  void testCloseOutboundWithDefaultUser ()
  {
    try (final MockedStatic <APJdbcMetaManager> aMockJdbc = mockStatic (APJdbcMetaManager.class))
    {
      final IOutboundTransactionManager aTxMgr = mock (IOutboundTransactionManager.class);
      final IOutboundTransaction aTx = mock (IOutboundTransaction.class);
      when (aTx.getID ()).thenReturn ("out-id-1");
      when (aTx.getStatus ()).thenReturn (EOutboundStatus.PERMANENTLY_FAILED);
      when (Integer.valueOf (aTx.getAttemptCount ())).thenReturn (Integer.valueOf (3));
      when (aTxMgr.getBySbdhInstanceID ("out-123")).thenReturn (aTx);
      aMockJdbc.when (APJdbcMetaManager::getOutboundTransactionMgr).thenReturn (aTxMgr);

      final ITransactionAuditManager aAuditMgr = mock (ITransactionAuditManager.class);
      final OperationsAuditInterceptor aInterceptor = new OperationsAuditInterceptor (aAuditMgr);

      final MockHttpServletRequest aReq = new MockHttpServletRequest ("POST", "/api/ops/outbound/out-123/close");
      aReq.setAttribute (HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of ("sbdhInstanceID", "out-123"));

      final MockHttpServletResponse aResp = new MockHttpServletResponse ();
      aResp.setStatus (200);

      aInterceptor.preHandle (aReq, aResp, new Object ());
      aInterceptor.afterCompletion (aReq, aResp, new Object (), null);

      verify (aAuditMgr).recordAudit ("out-id-1",
                                      "out-123",
                                      "OUTBOUND",
                                      "OPERATOR_ACTION",
                                      "CLOSE_OUTBOUND",
                                      "permanently_failed",
                                      null,
                                      Integer.valueOf (3),
                                      "SYSTEM",
                                      "Manual operator close initiated");
    }
  }

  @Test
  void testConflictNotAudited ()
  {
    try (final MockedStatic <APJdbcMetaManager> aMockJdbc = mockStatic (APJdbcMetaManager.class))
    {
      final IInboundTransactionManager aTxMgr = mock (IInboundTransactionManager.class);
      final IInboundTransaction aTx = mock (IInboundTransaction.class);
      when (aTx.getID ()).thenReturn ("tx-id-conflict");
      when (aTx.getStatus ()).thenReturn (EInboundStatus.FORWARDING);
      when (Integer.valueOf (aTx.getAttemptCount ())).thenReturn (Integer.valueOf (1));
      when (aTxMgr.getBySbdhInstanceID ("tx-conflict")).thenReturn (aTx);
      aMockJdbc.when (APJdbcMetaManager::getInboundTransactionMgr).thenReturn (aTxMgr);

      final ITransactionAuditManager aAuditMgr = mock (ITransactionAuditManager.class);
      final OperationsAuditInterceptor aInterceptor = new OperationsAuditInterceptor (aAuditMgr);

      final MockHttpServletRequest aReq = new MockHttpServletRequest ("POST", "/api/ops/inbound/tx-conflict/replay");
      aReq.setAttribute (HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of ("sbdhInstanceID", "tx-conflict"));

      final MockHttpServletResponse aResp = new MockHttpServletResponse ();
      aResp.setStatus (409);

      aInterceptor.preHandle (aReq, aResp, new Object ());
      aInterceptor.afterCompletion (aReq, aResp, new Object (), null);

      verify (aAuditMgr, never ()).recordAudit (any (), any (), any (), any (), any (), any (), any (), any (), any (), any ());
    }
  }
}
