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

import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.phoss.ap.api.IInboundTransactionManager;
import com.helger.phoss.ap.api.IOutboundTransactionManager;
import com.helger.phoss.ap.api.model.IInboundTransaction;
import com.helger.phoss.ap.api.model.IOutboundTransaction;
import com.helger.phoss.ap.audit.ITransactionAuditManager;
import com.helger.phoss.ap.db.APJdbcMetaManager;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Spring MVC {@link HandlerInterceptor} that automatically records operator audit events for
 * operational {@code POST /api/ops/...} actions (replay, reverify-and-forward, close) without
 * modifying the base {@code OperationsController}.
 * <p>
 * Reads the operator identity from the {@code X-Audit-User} HTTP header (defaulting to
 * {@code "SYSTEM"}).
 *
 * @author Philip Helger
 */
public class OperationsAuditInterceptor implements HandlerInterceptor
{
  public static final String HEADER_AUDIT_USER = "X-Audit-User";

  private static final Logger LOGGER = LoggerFactory.getLogger (OperationsAuditInterceptor.class);
  private static final String ATTR_AUDIT_CTX = OperationsAuditInterceptor.class.getName () + ".AUDIT_CTX";

  private final ITransactionAuditManager m_aAuditMgr;

  private record AuditContext (String sTransactionID,
                               String sSbdhInstanceID,
                               String sDirection,
                               String sAction,
                               String sFromStatus,
                               Integer aAttemptCount,
                               String sPerformedBy,
                               String sDetails)
  {}

  public OperationsAuditInterceptor (@NonNull final ITransactionAuditManager aAuditMgr)
  {
    ValueEnforcer.notNull (aAuditMgr, "AuditMgr");
    m_aAuditMgr = aAuditMgr;
  }

  @NonNull
  private static String _resolveUser (@Nullable final String sHeaderUser)
  {
    if (sHeaderUser != null && !sHeaderUser.trim ().isEmpty ())
      return sHeaderUser.trim ();
    return "SYSTEM";
  }

  @Nullable
  @SuppressWarnings ("unchecked")
  private static String _extractSbdhInstanceID (@NonNull final HttpServletRequest aRequest)
  {
    final Object aAttr = aRequest.getAttribute (HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
    if (aAttr instanceof final Map <?, ?> aMap)
    {
      final Object aVal = aMap.get ("sbdhInstanceID");
      if (aVal instanceof final String s && !s.isEmpty ())
        return s;
    }
    return null;
  }

  @Override
  public boolean preHandle (@NonNull final HttpServletRequest aRequest,
                            @NonNull final HttpServletResponse aResponse,
                            @NonNull final Object aHandler)
  {
    if (!"POST".equalsIgnoreCase (aRequest.getMethod ()))
      return true;

    final String sUri = aRequest.getRequestURI ();
    if (sUri == null)
      return true;

    final String sSbdhInstanceID = _extractSbdhInstanceID (aRequest);
    if (sSbdhInstanceID == null)
      return true;

    final String sDirection;
    final String sAction;
    final String sDetails;

    if (sUri.contains ("/api/ops/inbound/") && sUri.endsWith ("/replay"))
    {
      sDirection = "INBOUND";
      sAction = "REPLAY_INBOUND";
      sDetails = "Manual operator replay initiated";
    }
    else if (sUri.contains ("/api/ops/inbound/") && sUri.endsWith ("/reverify-and-forward"))
    {
      sDirection = "INBOUND";
      sAction = "REVERIFY_AND_FORWARD_INBOUND";
      sDetails = "Manual operator reverify and forward initiated";
    }
    else if (sUri.contains ("/api/ops/inbound/") && sUri.endsWith ("/close"))
    {
      sDirection = "INBOUND";
      sAction = "CLOSE_INBOUND";
      sDetails = "Manual operator close initiated";
    }
    else if (sUri.contains ("/api/ops/outbound/") && sUri.endsWith ("/replay"))
    {
      sDirection = "OUTBOUND";
      sAction = "REPLAY_OUTBOUND";
      sDetails = "Manual operator replay initiated";
    }
    else if (sUri.contains ("/api/ops/outbound/") && sUri.endsWith ("/close"))
    {
      sDirection = "OUTBOUND";
      sAction = "CLOSE_OUTBOUND";
      sDetails = "Manual operator close initiated";
    }
    else
    {
      return true;
    }

    try
    {
      String sTxID = null;
      String sFromStatus = null;
      Integer aAttemptCount = null;

      if ("INBOUND".equals (sDirection))
      {
        final IInboundTransactionManager aTxMgr = APJdbcMetaManager.getInboundTransactionMgr ();
        final IInboundTransaction aTx = aTxMgr.getBySbdhInstanceID (sSbdhInstanceID);
        if (aTx != null)
        {
          sTxID = aTx.getID ();
          sFromStatus = aTx.getStatus () != null ? aTx.getStatus ().getID () : null;
          aAttemptCount = Integer.valueOf (aTx.getAttemptCount ());
        }
      }
      else
      {
        final IOutboundTransactionManager aTxMgr = APJdbcMetaManager.getOutboundTransactionMgr ();
        final IOutboundTransaction aTx = aTxMgr.getBySbdhInstanceID (sSbdhInstanceID);
        if (aTx != null)
        {
          sTxID = aTx.getID ();
          sFromStatus = aTx.getStatus () != null ? aTx.getStatus ().getID () : null;
          aAttemptCount = Integer.valueOf (aTx.getAttemptCount ());
        }
      }

      if (sTxID != null)
      {
        final String sPerformedBy = _resolveUser (aRequest.getHeader (HEADER_AUDIT_USER));
        aRequest.setAttribute (ATTR_AUDIT_CTX,
                               new AuditContext (sTxID,
                                                 sSbdhInstanceID,
                                                 sDirection,
                                                 sAction,
                                                 sFromStatus,
                                                 aAttemptCount,
                                                 sPerformedBy,
                                                 sDetails));
      }
    }
    catch (final Exception ex)
    {
      LOGGER.warn ("Failed to capture pre-operation audit context for " + sAction + " on '" + sSbdhInstanceID + "'", ex);
    }

    return true;
  }

  @Override
  public void afterCompletion (@NonNull final HttpServletRequest aRequest,
                               @NonNull final HttpServletResponse aResponse,
                               @NonNull final Object aHandler,
                               @Nullable final Exception aEx)
  {
    final Object aAttr = aRequest.getAttribute (ATTR_AUDIT_CTX);
    if (!(aAttr instanceof final AuditContext aCtx))
      return;

    final int nStatus = aResponse.getStatus ();
    // Only record when the operation was actually initiated (2xx success or 5xx execution failure),
    // not when rejected upfront with 400/404/409 (e.g. invalid status or lost claim).
    if (!((nStatus >= 200 && nStatus < 300) || nStatus >= 500))
      return;

    try
    {
      m_aAuditMgr.recordAudit (aCtx.sTransactionID (),
                               aCtx.sSbdhInstanceID (),
                               aCtx.sDirection (),
                               "OPERATOR_ACTION",
                               aCtx.sAction (),
                               aCtx.sFromStatus (),
                               null,
                               aCtx.aAttemptCount (),
                               aCtx.sPerformedBy (),
                               aCtx.sDetails ());
    }
    catch (final Exception ex)
    {
      LOGGER.error ("Failed to record operator audit event for " +
                    aCtx.sAction () +
                    " on '" +
                    aCtx.sSbdhInstanceID () +
                    "'",
                    ex);
    }
  }
}
