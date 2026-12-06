/*******************************************************************************
 * Copyright 2026 Internet2
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 ******************************************************************************/
package edu.internet2.middleware.grouper.authentication;

import java.util.ArrayList;
import java.util.List;

/**
 * GRP-7652: what one run of {@link GrouperOAuthSigningKeyRotate} did.  toString() is a one line summary
 * for GSH output and the daemon log.
 */
public class GrouperOAuthSigningKeyRotateResult {

  /** kid of the key created by this run, or null if none was created */
  private String createdKid;

  /** when the created key starts signing (millis since 1970), or null if none was created */
  private Long createdKeyActivateMillis;

  /** why no key was created, or null if one was */
  private String notRotatedReason;

  /** kids of the keys removed by this run ("legacy" for the key with no kid) */
  private List<String> removedKids = new ArrayList<String>();

  /** kid of the key which signs after this run ("legacy" for the key with no kid), or null if none */
  private String signingKid;

  /** point in time config rows deleted by the history cleanup */
  private int pitConfigRowsDeleted;

  /** config audit entries deleted by the history cleanup */
  private int auditEntriesDeleted;

  /**
   * @return kid of the key created by this run, or null if none was created
   */
  public String getCreatedKid() {
    return this.createdKid;
  }

  /**
   * @param createdKid1
   */
  public void setCreatedKid(String createdKid1) {
    this.createdKid = createdKid1;
  }

  /**
   * @return when the created key starts signing (millis since 1970), or null if none was created
   */
  public Long getCreatedKeyActivateMillis() {
    return this.createdKeyActivateMillis;
  }

  /**
   * @param createdKeyActivateMillis1
   */
  public void setCreatedKeyActivateMillis(Long createdKeyActivateMillis1) {
    this.createdKeyActivateMillis = createdKeyActivateMillis1;
  }

  /**
   * @return why no key was created, or null if one was
   */
  public String getNotRotatedReason() {
    return this.notRotatedReason;
  }

  /**
   * @param notRotatedReason1
   */
  public void setNotRotatedReason(String notRotatedReason1) {
    this.notRotatedReason = notRotatedReason1;
  }

  /**
   * @return kids of the keys removed by this run ("legacy" for the key with no kid)
   */
  public List<String> getRemovedKids() {
    return this.removedKids;
  }

  /**
   * @return kid of the key which signs after this run ("legacy" for the key with no kid), or null if none
   */
  public String getSigningKid() {
    return this.signingKid;
  }

  /**
   * @param signingKid1
   */
  public void setSigningKid(String signingKid1) {
    this.signingKid = signingKid1;
  }

  /**
   * @return point in time config rows deleted by the history cleanup
   */
  public int getPitConfigRowsDeleted() {
    return this.pitConfigRowsDeleted;
  }

  /**
   * @param pitConfigRowsDeleted1
   */
  public void setPitConfigRowsDeleted(int pitConfigRowsDeleted1) {
    this.pitConfigRowsDeleted = pitConfigRowsDeleted1;
  }

  /**
   * @return config audit entries deleted by the history cleanup
   */
  public int getAuditEntriesDeleted() {
    return this.auditEntriesDeleted;
  }

  /**
   * @param auditEntriesDeleted1
   */
  public void setAuditEntriesDeleted(int auditEntriesDeleted1) {
    this.auditEntriesDeleted = auditEntriesDeleted1;
  }

  /**
   * one line summary for GSH and the daemon log
   */
  @Override
  public String toString() {
    StringBuilder result = new StringBuilder();
    if (this.createdKid != null) {
      result.append("Created key ").append(this.createdKid).append(", signs from ")
        .append(new java.util.Date(this.createdKeyActivateMillis)).append(". ");
    } else {
      result.append("No key created: ").append(this.notRotatedReason).append(". ");
    }
    result.append("Removed keys: ").append(this.removedKids.isEmpty() ? "none" : this.removedKids.toString()).append(". ");
    result.append("Signing key: ").append(this.signingKid == null ? "none" : this.signingKid).append(". ");
    result.append("History deleted: ").append(this.pitConfigRowsDeleted).append(" point in time config rows, ")
      .append(this.auditEntriesDeleted).append(" audit entries.");
    return result.toString();
  }
}
