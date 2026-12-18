/**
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
 */
package edu.internet2.middleware.grouper.membership;

import java.sql.Timestamp;
import java.text.SimpleDateFormat;

import edu.internet2.middleware.grouper.audit.AuditEntry;
import edu.internet2.middleware.grouper.audit.AuditType;

/**
 * <pre>
 * Enabled (start) and disabled (end) times on group membership audit entries.
 *
 * The membership row only holds the current times, so once a time is changed, or the membership
 * is disabled or removed, the time that was set before can only be found in the audit log.
 * MEMBERSHIP_GROUP_ADD and MEMBERSHIP_GROUP_DELETE carry enabledTime and disabledTime, and
 * MEMBERSHIP_GROUP_UPDATE also carries enabledTimeOld and disabledTimeOld, as millis since 1970
 * in the audit entry int columns (int01 to int04).  The description names the same times.
 * </pre>
 */
public class MembershipDateAudit {

  /** audit label for the enabled (start) time, millis since 1970 */
  public static final String LABEL_ENABLED_TIME = "enabledTime";

  /** audit label for the disabled (end) time, millis since 1970 */
  public static final String LABEL_DISABLED_TIME = "disabledTime";

  /** audit label for the enabled (start) time before an update, millis since 1970 */
  public static final String LABEL_ENABLED_TIME_OLD = "enabledTimeOld";

  /** audit label for the disabled (end) time before an update, millis since 1970 */
  public static final String LABEL_DISABLED_TIME_OLD = "disabledTimeOld";

  /**
   * no instances
   */
  private MembershipDateAudit() {
  }

  /**
   * put the enabled and disabled times in the audit entry, if the audit type has those labels
   * @param auditEntry
   * @param enabledTime can be null
   * @param disabledTime can be null
   */
  public static void assignTimes(AuditEntry auditEntry, Timestamp enabledTime, Timestamp disabledTime) {
    assignTime(auditEntry, LABEL_ENABLED_TIME, enabledTime);
    assignTime(auditEntry, LABEL_DISABLED_TIME, disabledTime);
  }

  /**
   * put the enabled and disabled times from before an update in the audit entry, if the audit
   * type has those labels
   * @param auditEntry
   * @param enabledTimeOld can be null
   * @param disabledTimeOld can be null
   */
  public static void assignOldTimes(AuditEntry auditEntry, Timestamp enabledTimeOld, Timestamp disabledTimeOld) {
    assignTime(auditEntry, LABEL_ENABLED_TIME_OLD, enabledTimeOld);
    assignTime(auditEntry, LABEL_DISABLED_TIME_OLD, disabledTimeOld);
  }

  /**
   * put a time in the audit entry if it is set and the audit type has the label
   * @param auditEntry
   * @param label
   * @param time
   */
  private static void assignTime(AuditEntry auditEntry, String label, Timestamp time) {
    if (time == null) {
      return;
    }
    AuditType auditType = auditEntry.getAuditType();
    if (auditType.retrieveAuditEntryFieldForLabel(label, false) == null) {
      return;
    }
    auditEntry.assignIntValue(auditType, label, time.getTime());
  }

  /**
   * format a time for an audit description
   * @param timestamp
   * @return the string or null
   */
  public static String formatTime(Timestamp timestamp) {
    // same format Group.addOrEditMember() has always used in its audit description
    return timestamp == null ? null : new SimpleDateFormat("yyyy/MM/dd h:mm a").format(timestamp);
  }

  /**
   * description part for the times on an added membership, empty if neither time is set
   * @param enabledTime
   * @param disabledTime
   * @return e.g. ", enabledTime: null, disabledTime: 2026/12/31 5:00 PM"
   */
  public static String timesDescription(Timestamp enabledTime, Timestamp disabledTime) {
    if (enabledTime == null && disabledTime == null) {
      return "";
    }
    return ", enabledTime: " + formatTime(enabledTime) + ", disabledTime: " + formatTime(disabledTime);
  }

  /**
   * description part for the times on an updated membership, old and new
   * @param enabledTimeOld
   * @param disabledTimeOld
   * @param enabledTime
   * @param disabledTime
   * @return e.g. ", enabledTime: null -> null, disabledTime: null -> 2026/12/31 5:00 PM"
   */
  public static String timesDescription(Timestamp enabledTimeOld, Timestamp disabledTimeOld,
      Timestamp enabledTime, Timestamp disabledTime) {
    return ", enabledTime: " + formatTime(enabledTimeOld) + " -> " + formatTime(enabledTime)
        + ", disabledTime: " + formatTime(disabledTimeOld) + " -> " + formatTime(disabledTime);
  }
}
