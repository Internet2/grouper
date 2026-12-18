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
package edu.internet2.middleware.grouper.membership;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import edu.internet2.middleware.grouper.Field;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.Membership;
import edu.internet2.middleware.grouper.MembershipFinder;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.abac.GrouperAbacScriptedGroup;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.exception.InsufficientPrivilegeException;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceFormerStep;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineMoment;
import edu.internet2.middleware.grouper.misc.CompositeType;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.privs.NamingPrivilege;
import edu.internet2.middleware.grouper.privs.Privilege;
import edu.internet2.middleware.grouper.subj.SubjectHelper;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.subject.Subject;

/**
 * <pre>
 * Explain why a subject is a member of a group, or has a privilege on it: every visible path from the subject to
 * the group, through nested groups and composite factors.  Runs as the user of the current grouper
 * session, with the same rules as the UI trace screens:
 *
 *  - tracing members needs READ on the group, tracing a privilege needs ADMIN on the group
 *  - a folder (assignStem) or attribute definition (assignAttributeDef) is a privilege trace only: of one
 *    privilege (assignField), or of all of them when no field is assigned.  It needs STEM_ADMIN on the folder or
 *    ATTR_ADMIN on the attribute definition.  The last step of each path is the folder or attribute definition
 *  - a path through a group the caller cannot READ is not returned, only counted (pathsHiddenCount), except
 *    through a composite factor the caller cannot READ: that path is neither returned nor counted
 *  - the other factor of a composite on a path is returned only if the caller can VIEW it
 *  - a privilege trace also includes privileges granted to everyone (EveryEntity)
 *  - each step that is a direct membership has the membership's enabled and disabled dates, if it has them
 *  - whether the subject is a member (or has the privilege) comes from Grouper's own check, not from the paths:
 *    a path can be missing (e.g. through a composite factor the caller cannot read, or a sysadmin's privileges),
 *    and then isPathsNotTraceable() is true
 *  - the group the subject is directly in is marked if it is a scripted (JEXL) group, so the membership
 *    comes from its script, only if the caller can read the group's attributes (GROUP_ATTR_READ).  why the
 *    script selects the subject is not traced here: that analysis writes rows (see analyzeJexlScriptHtml)
 *  - optionally (assignIncludeFormer), when there is no current path, the path of the most recent former
 *    membership, from point in time data, see MembershipTraceHistory
 *  - optionally (assignIncludeTimeline), the timeline of the subject's membership changes in the path groups,
 *    with user audit, point in time and provisioning events (each can be turned off), see MembershipTraceHistory
 *
 * new MembershipTrace().assignGroup(group).assignSubject(subject).trace().getPaths();
 * new MembershipTrace().assignGroup(group).assignSubject(subject).assignField(AccessPrivilege.UPDATE.getField()).trace();
 * new MembershipTrace().assignStem(stem).assignSubject(subject).trace();
 * </pre>
 * @author shilen
 */
public class MembershipTrace {

  /**
   * one step of a path: the subject (or the group before it on the path) is in this group
   */
  public static class MembershipTraceStep {

    /** the group of this step, null if the step is the privilege on the traced folder or attribute definition */
    private Group group;

    /** the traced folder, if this step is the privilege on it */
    private Stem stem;

    /** the traced attribute definition, if this step is the privilege on it */
    private AttributeDef attributeDef;

    /**
     * @return the traced folder, if this step is the privilege on it (last step of a folder privilege path)
     */
    public Stem getStem() {
      return this.stem;
    }

    /**
     * @return the traced attribute definition, if this step is the privilege on it (last step of an attribute
     * definition privilege path)
     */
    public AttributeDef getAttributeDef() {
      return this.attributeDef;
    }

    /**
     * true if this step is the privilege on the traced group, folder or attribute definition (last step of a
     * privilege path), not a membership
     */
    private boolean privilege;

    /** true if the group of this step is a composite, and the path goes through one of its factors */
    private boolean composite;

    /** the composite type if composite */
    private CompositeType compositeType;

    /** true if the path goes through the left factor of the composite */
    private boolean pathThroughLeftFactor;

    /** the other factor of the composite, null if not composite or the caller cannot VIEW it */
    private Group otherFactor;

    /** true if the composite has another factor the caller cannot VIEW */
    private boolean otherFactorHidden;

    /** true if this is the group the subject is directly in, and it is a scripted (JEXL) group */
    private boolean scriptedGroup;

    /** when the direct membership of this step starts, if it has a date */
    private Timestamp enabledTime;

    /** when the direct membership of this step ends, if it has a date */
    private Timestamp disabledTime;

    /** the direct membership of this step, if it is one */
    private Membership immediateMembership;

    /**
     * @return the direct membership of this step (the subject, or the previous group on the path, in this group),
     * null if the step is not a direct membership
     */
    public Membership getImmediateMembership() {
      return this.immediateMembership;
    }

    /**
     * @return when the direct membership of this step starts (the subject, or the previous group on the path, in
     * this group), null if it has no date or the step is not a direct membership
     */
    public Timestamp getEnabledTime() {
      return this.enabledTime;
    }

    /**
     * @return when the direct membership of this step ends, null if it has no date or the step is not a direct
     * membership
     */
    public Timestamp getDisabledTime() {
      return this.disabledTime;
    }

    /**
     * @return true if this is the group the subject is directly in, and it is a scripted (JEXL) group, so the
     * membership comes from its script
     */
    public boolean isScriptedGroup() {
      return this.scriptedGroup;
    }

    /**
     * @return the group of this step, null if the step is the privilege on the traced folder or attribute definition
     */
    public Group getGroup() {
      return this.group;
    }

    /**
     * @return true if this step is the privilege on the traced group, folder or attribute definition (last step of
     * a privilege path), not a membership
     */
    public boolean isPrivilege() {
      return this.privilege;
    }

    /**
     * @return true if the group of this step is a composite, and the path goes through one of its factors
     */
    public boolean isComposite() {
      return this.composite;
    }

    /**
     * @return the composite type if composite
     */
    public CompositeType getCompositeType() {
      return this.compositeType;
    }

    /**
     * @return true if the path goes through the left factor of the composite
     */
    public boolean isPathThroughLeftFactor() {
      return this.pathThroughLeftFactor;
    }

    /**
     * @return the other factor of the composite, null if not composite or the caller cannot VIEW it
     */
    public Group getOtherFactor() {
      return this.otherFactor;
    }

    /**
     * @return true if the composite has another factor the caller cannot VIEW
     */
    public boolean isOtherFactorHidden() {
      return this.otherFactorHidden;
    }
  }

  /**
   * one path from the subject to the group
   */
  public static class MembershipTracePath {

    /** immediate, effective or composite */
    private MembershipType membershipType;

    /** true if the path is a privilege granted to everyone (EveryEntity), not to the subject */
    private boolean everyEntity;

    /** the privileges assigned by this path (privilege trace only) */
    private Set<Field> fields = new LinkedHashSet<Field>();

    /** the privileges assigned by this path and the privileges they imply (privilege trace only) */
    private Set<Field> fieldsIncludingImplied = new LinkedHashSet<Field>();

    /** the steps, first is the group the subject is directly in, last is the traced group */
    private List<MembershipTraceStep> steps = new ArrayList<MembershipTraceStep>();

    /**
     * @return immediate, effective or composite
     */
    public MembershipType getMembershipType() {
      return this.membershipType;
    }

    /**
     * @return true if the path is a privilege granted to everyone (EveryEntity), not to the subject
     */
    public boolean isEveryEntity() {
      return this.everyEntity;
    }

    /**
     * @return the privileges assigned by this path (privilege trace only)
     */
    public Set<Field> getFields() {
      return this.fields;
    }

    /**
     * @return the privileges assigned by this path and the privileges they imply (privilege trace only)
     */
    public Set<Field> getFieldsIncludingImplied() {
      return this.fieldsIncludingImplied;
    }

    /**
     * @return the steps, first is the group the subject is directly in, last is the traced group
     */
    public List<MembershipTraceStep> getSteps() {
      return this.steps;
    }
  }

  /** the group to trace */
  private Group group;

  /** or the folder to trace privileges on */
  private Stem stem;

  /** or the attribute definition to trace privileges on */
  private AttributeDef attributeDef;

  /** the subject to trace */
  private Subject subject;

  /** null or the members list to trace membership, or a privilege list.  for a folder or attribute definition,
   * null for all privileges */
  private Field field;

  /** true to trace all privileges on the group */
  private boolean allPrivileges = false;

  /** the paths the caller is allowed to see, at most maxPaths */
  private List<MembershipTracePath> paths = new ArrayList<MembershipTracePath>();

  /** null for all, or the most paths to return with their details.  the rest are only counted */
  private Integer maxPaths;

  /** the number of paths the caller is allowed to see, including those past maxPaths */
  private int pathsVisibleCount = 0;

  /** from Grouper's membership or privilege check, not from the paths */
  private boolean hasMembership = false;

  /** the number of paths through groups the caller cannot READ */
  private int pathsHiddenCount = 0;

  /** true to look for a former membership when there is no current path (membership traces only) */
  private boolean includeFormer = false;

  /** true to build the timeline (membership traces only) */
  private boolean includeTimeline = false;

  /** include user audit events in the timeline */
  private boolean timelineUserAudit = true;

  /** include point in time events in the timeline */
  private boolean timelinePointInTime = true;

  /** include provisioning events in the timeline */
  private boolean timelineProvisioning = true;

  /** how many groups the timeline events name can be added to the states */
  private int timelineAdditionalStatesCount = 10;

  /** timeline events are looked for this many seconds before and after each moment */
  private int timelineEventsTimeRangeInSeconds = 90;

  /** the history part, null if no history was asked for or the subject is not a member object */
  private MembershipTraceHistory history = null;

  /**
   * build the timeline of the subject's membership changes in the path groups, from point in time data, user
   * audits and provisioning (membership traces only, see MembershipTraceHistory).  Off by default: it runs
   * many queries.  Which events it includes: assignTimelineUserAudit, assignTimelinePointInTime,
   * assignTimelineProvisioning, all on by default
   * @param theIncludeTimeline
   * @return this for chaining
   */
  public MembershipTrace assignIncludeTimeline(boolean theIncludeTimeline) {
    this.includeTimeline = theIncludeTimeline;
    return this;
  }

  /**
   * @param theTimelineUserAudit include user audit events (membership added, updated, removed, path group
   * deleted) in the timeline, default true
   * @return this for chaining
   */
  public MembershipTrace assignTimelineUserAudit(boolean theTimelineUserAudit) {
    this.timelineUserAudit = theTimelineUserAudit;
    return this;
  }

  /**
   * @param theTimelinePointInTime include point in time events (the subject's memberships starting and ending)
   * in the timeline, default true
   * @return this for chaining
   */
  public MembershipTrace assignTimelinePointInTime(boolean theTimelinePointInTime) {
    this.timelinePointInTime = theTimelinePointInTime;
    return this;
  }

  /**
   * @param theTimelineProvisioning include provisioning events (the membership put in or taken out of a
   * target) in the timeline, default true
   * @return this for chaining
   */
  public MembershipTrace assignTimelineProvisioning(boolean theTimelineProvisioning) {
    this.timelineProvisioning = theTimelineProvisioning;
    return this;
  }

  /**
   * @param theTimelineAdditionalStatesCount how many groups the timeline events name (besides the path groups)
   * get a state, default 10
   * @return this for chaining
   */
  public MembershipTrace assignTimelineAdditionalStatesCount(int theTimelineAdditionalStatesCount) {
    this.timelineAdditionalStatesCount = theTimelineAdditionalStatesCount;
    return this;
  }

  /**
   * @param theTimelineEventsTimeRangeInSeconds timeline events are looked for this many seconds before and after
   * each moment, default 90
   * @return this for chaining
   */
  public MembershipTrace assignTimelineEventsTimeRangeInSeconds(int theTimelineEventsTimeRangeInSeconds) {
    this.timelineEventsTimeRangeInSeconds = theTimelineEventsTimeRangeInSeconds;
    return this;
  }

  /**
   * @return the timeline (see MembershipTraceHistory), most recent moment first, null if not asked for or the
   * subject is not in point in time yet, empty if there is nothing to show (e.g. the group is not in point in time
   * yet)
   */
  public List<MembershipTraceTimelineMoment> getTimelineMoments() {
    return this.history == null ? null : this.history.getTimelineMoments();
  }

  /**
   * @return true if the timeline stopped at its most recent moments (at most 11) and older ones were left out
   */
  public boolean isTimelineOlderMomentsNotShown() {
    return this.history != null && this.history.isTimelineOlderMomentsNotShown();
  }

  /**
   * look for a former membership when the subject has no current path, from point in time data (membership
   * traces only).  Off by default: it queries the point in time tables
   * @param theIncludeFormer
   * @return this for chaining
   */
  public MembershipTrace assignIncludeFormer(boolean theIncludeFormer) {
    this.includeFormer = theIncludeFormer;
    return this;
  }

  /**
   * @return the former path (see MembershipTraceHistory), null if not asked for, the subject has a current path,
   * there is no former membership, or it cannot be shown (see isFormerPathNotTraceable)
   */
  public List<MembershipTraceFormerStep> getFormerSteps() {
    return this.history == null ? null : this.history.getFormerSteps();
  }

  /**
   * @return true if there is a former membership but a group on its path cannot be read by the caller (or was
   * deleted), or the point in time records do not line up, so it is not shown
   */
  public boolean isFormerPathNotTraceable() {
    return this.history != null && this.history.isFormerPathNotTraceable();
  }

  /**
   * @param theGroup the group to trace
   * @return this for chaining
   */
  public MembershipTrace assignGroup(Group theGroup) {
    this.group = theGroup;
    return this;
  }

  /**
   * @param theStem the folder to trace privileges on, instead of a group
   * @return this for chaining
   */
  public MembershipTrace assignStem(Stem theStem) {
    this.stem = theStem;
    return this;
  }

  /**
   * @param theAttributeDef the attribute definition to trace privileges on, instead of a group
   * @return this for chaining
   */
  public MembershipTrace assignAttributeDef(AttributeDef theAttributeDef) {
    this.attributeDef = theAttributeDef;
    return this;
  }

  /**
   * @param theSubject the subject to trace
   * @return this for chaining
   */
  public MembershipTrace assignSubject(Subject theSubject) {
    this.subject = theSubject;
    return this;
  }

  /**
   * @param theField for a group: null or the members list to trace membership, or a group privilege list (e.g.
   * updaters).  custom lists are not traced: they can have their own read privilege.  for a folder or attribute
   * definition: null for all privileges, or one of its privilege lists
   * @return this for chaining
   */
  public MembershipTrace assignField(Field theField) {
    this.field = theField;
    return this;
  }

  /**
   * trace all privileges on the group, not one (like the UI group privilege trace).  for a folder or attribute
   * definition, leaving the field out does the same
   * @param theAllPrivileges
   * @return this for chaining
   */
  public MembershipTrace assignAllPrivileges(boolean theAllPrivileges) {
    this.allPrivileges = theAllPrivileges;
    return this;
  }

  /**
   * @param theMaxPaths the most paths to return with their details, the rest are only counted
   * @return this for chaining
   */
  public MembershipTrace assignMaxPaths(int theMaxPaths) {
    this.maxPaths = theMaxPaths;
    return this;
  }

  /**
   * @return true if tracing a privilege, false if tracing membership
   */
  public boolean isPrivilegeTrace() {
    if (this.stem != null || this.attributeDef != null || this.allPrivileges) {
      return true;
    }
    return this.field != null && this.field.isGroupAccessField();
  }

  /**
   * @return the paths the caller is allowed to see, at most maxPaths if assigned
   */
  public List<MembershipTracePath> getPaths() {
    return this.paths;
  }

  /**
   * @return the number of paths through groups the caller cannot READ.  paths through a composite factor the
   * caller cannot READ are not counted: the analysis does not look inside the factor
   */
  public int getPathsHiddenCount() {
    return this.pathsHiddenCount;
  }

  /**
   * @return the number of paths the caller is allowed to see, including those past maxPaths
   */
  public int getPathsVisibleCount() {
    return this.pathsVisibleCount;
  }

  /**
   * @return true if the subject is a member (or has the privilege), from Grouper's own check
   */
  public boolean isHasMembership() {
    return this.hasMembership;
  }

  /**
   * @return true if the subject is a member (or has the privilege) but no path was found, visible or hidden:
   * e.g. through a composite factor the caller cannot read, or a sysadmin's privileges
   */
  public boolean isPathsNotTraceable() {
    return this.hasMembership && this.pathsVisibleCount == 0 && this.pathsHiddenCount == 0;
  }

  /**
   * trace the paths as the user of the current grouper session
   * @return this for chaining
   * @throws InsufficientPrivilegeException if the caller cannot READ the group (membership) or ADMIN it (privilege),
   * or cannot STEM_ADMIN the folder or ATTR_ADMIN the attribute definition
   */
  public MembershipTrace trace() {

    int ownerCount = (this.group == null ? 0 : 1) + (this.stem == null ? 0 : 1) + (this.attributeDef == null ? 0 : 1);
    if (ownerCount != 1) {
      throw new RuntimeException("assign one of group, stem, or attributeDef");
    }
    if (this.subject == null) {
      throw new RuntimeException("subject is required");
    }
    if (this.field != null) {
      if (this.allPrivileges) {
        throw new RuntimeException("assign a field or all privileges, not both");
      }
      if (this.group != null && !this.field.equals(Group.getDefaultList()) && !this.field.isGroupAccessField()) {
        throw new RuntimeException("field must be the members list or a group privilege: " + this.field.getName());
      }
      if (this.stem != null && !this.field.isStemListField()) {
        throw new RuntimeException("field must be a folder privilege: " + this.field.getName());
      }
      // the folder privilege analysis (NamingPrivilege.ALL_PRIVILEGES) does not include stem view, so its paths
      // would never be found
      if (this.stem != null && this.field.equals(NamingPrivilege.STEM_VIEW.getField())) {
        throw new RuntimeException("tracing the folder view privilege is not supported: " + this.field.getName());
      }
      if (this.attributeDef != null && !this.field.isAttributeDefListField()) {
        throw new RuntimeException("field must be an attribute definition privilege: " + this.field.getName());
      }
    }

    this.paths = new ArrayList<MembershipTracePath>();
    this.pathsHiddenCount = 0;
    this.pathsVisibleCount = 0;
    this.history = null;

    GrouperSession grouperSession = GrouperSession.staticGrouperSession();
    Subject callingSubject = grouperSession.getSubject();

    // the same rules as MembershipPathGroup and the UI: without these it returns no paths, which would look like
    // no membership
    boolean privilegeTrace = this.isPrivilegeTrace();
    if (this.group != null) {
      String privilegeNeeded = privilegeTrace ? AccessPrivilege.ADMIN.getName() : AccessPrivilege.READ.getName();
      if (!this.group.canHavePrivilege(callingSubject, privilegeNeeded, false)) {
        throw new InsufficientPrivilegeException("Tracing " + (privilegeTrace ? "privileges" : "memberships")
            + " needs " + privilegeNeeded.toUpperCase() + " on group: " + this.group.getName());
      }
    } else if (this.stem != null) {
      if (!this.stem.canHavePrivilege(callingSubject, NamingPrivilege.STEM_ADMIN.getName(), false)) {
        throw new InsufficientPrivilegeException("Tracing privileges needs STEM_ADMIN on folder: " + this.stem.getName());
      }
    } else {
      if (!this.attributeDef.getPrivilegeDelegate().canHavePrivilege(callingSubject, AttributeDefPrivilege.ATTR_ADMIN.getName(), false)) {
        throw new InsufficientPrivilegeException("Tracing privileges needs ATTR_ADMIN on attribute definition: "
            + this.attributeDef.getName());
      }
    }

    // the answer comes from Grouper's own check, the paths only explain it.  the caller is allowed to ask this:
    // READ lets them check membership, ADMIN lets them check privileges
    if (!privilegeTrace) {
      this.hasMembership = this.group.hasMember(this.subject);
    } else {
      // one privilege, or any of them
      Set<String> privilegeNames = new LinkedHashSet<String>();
      if (this.field != null) {
        privilegeNames.add(this.field.getName());
      } else {
        Set<Privilege> allPrivilegesOfOwner = this.group != null ? AccessPrivilege.ALL_PRIVILEGES
            : (this.stem != null ? NamingPrivilege.ALL_PRIVILEGES : AttributeDefPrivilege.ALL_PRIVILEGES);
        for (Privilege privilege : allPrivilegesOfOwner) {
          privilegeNames.add(privilege.getName());
        }
      }
      this.hasMembership = false;
      for (String privilegeName : privilegeNames) {
        boolean hasPrivilege;
        if (this.group != null) {
          hasPrivilege = this.group.canHavePrivilege(this.subject, privilegeName, false);
        } else if (this.stem != null) {
          hasPrivilege = this.stem.canHavePrivilege(this.subject, privilegeName, false);
        } else {
          hasPrivilege = this.attributeDef.getPrivilegeDelegate().canHavePrivilege(this.subject, privilegeName, false);
        }
        if (hasPrivilege) {
          this.hasMembership = true;
          break;
        }
      }
    }

    Member member = MemberFinder.findBySubject(grouperSession, this.subject, false);

    List<MembershipPath> membershipPaths = new ArrayList<MembershipPath>();
    List<Boolean> membershipPathsEveryEntity = new ArrayList<Boolean>();

    if (member != null) {
      if (privilegeTrace) {
        // all privileges, with the implied ones, then keep the paths that give the privilege asked for
        MembershipPathGroup membershipPathGroup = this.analyzePrivileges(member);
        // tracing EveryEntity itself: its paths are privileges granted to everyone
        boolean subjectIsEveryEntity = SubjectHelper.eq(this.subject, SubjectFinder.findAllSubject());
        for (MembershipPath membershipPath : GrouperUtil.nonNull(membershipPathGroup.getMembershipPaths())) {
          membershipPaths.add(membershipPath);
          membershipPathsEveryEntity.add(subjectIsEveryEntity);
        }
      } else {
        MembershipPathGroup membershipPathGroup = MembershipPathGroup.analyze(this.group, member, Group.getDefaultList());
        for (MembershipPath membershipPath : GrouperUtil.nonNull(membershipPathGroup.getMembershipPaths())) {
          membershipPaths.add(membershipPath);
          membershipPathsEveryEntity.add(false);
        }
      }
    }

    if (privilegeTrace) {
      // privileges granted to everyone apply to this subject too.  everyone cannot be a member of a group
      Member everyEntityMember = MemberFinder.findBySubject(grouperSession, SubjectFinder.findAllSubject(), false);
      if (everyEntityMember != null && (member == null || !everyEntityMember.getId().equals(member.getId()))) {
        MembershipPathGroup membershipPathGroup = this.analyzePrivileges(everyEntityMember);
        for (MembershipPath membershipPath : GrouperUtil.nonNull(membershipPathGroup.getMembershipPaths())) {
          membershipPaths.add(membershipPath);
          membershipPathsEveryEntity.add(true);
        }
      }
    }

    // history is about the members list, like the UI
    boolean history = !privilegeTrace && member != null && (this.includeFormer || this.includeTimeline);

    // the timeline is about the groups on every visible path, not only the ones returned
    Set<String> currentPathGroupIds = new LinkedHashSet<String>();

    for (int i = 0; i < membershipPaths.size(); i++) {
      MembershipPath membershipPath = membershipPaths.get(i);

      // no field (folder or attribute definition): every privilege
      if (privilegeTrace && this.field != null && !membershipPath.getFields().contains(this.field)
          && !membershipPath.getFieldsIncludingImplied().contains(this.field)) {
        continue;
      }

      if (!membershipPath.isPathAllowed()) {
        this.pathsHiddenCount++;
        continue;
      }

      this.pathsVisibleCount++;
      // details (dates, scripted group) only for the paths returned
      if (this.maxPaths == null || this.paths.size() < this.maxPaths) {
        this.paths.add(this.convertPath(membershipPath, membershipPathsEveryEntity.get(i), callingSubject));
      }

      if (history && this.includeTimeline) {
        this.addTimelineGroupIds(membershipPath, callingSubject, currentPathGroupIds);
      }
    }

    // like the UI trace screen: the former path only when there is no current path at all (not even a hidden one)
    boolean traceFormer = history && this.includeFormer && membershipPaths.size() == 0;

    // the point in time lookups only when there is history to trace
    if (traceFormer || (history && this.includeTimeline)) {
      this.history = new MembershipTraceHistory(this.group, member, Group.getDefaultList(), callingSubject);

      if (traceFormer) {
        this.history.traceFormer();
      }

      if (this.includeTimeline) {
        this.history.addCurrentPathGroupIds(currentPathGroupIds);
        this.history.assignTimelineUserAudit(this.timelineUserAudit);
        this.history.assignTimelinePointInTime(this.timelinePointInTime);
        this.history.assignTimelineProvisioning(this.timelineProvisioning);
        this.history.assignTimelineAdditionalStatesCount(this.timelineAdditionalStatesCount);
        this.history.assignTimelineEventsTimeRangeInSeconds(this.timelineEventsTimeRangeInSeconds);
        this.history.traceTimeline();
      }
    }

    return this;
  }

  /**
   * @param member the subject's member, or EveryEntity's
   * @return all privilege paths of the member on the traced group, folder or attribute definition
   */
  private MembershipPathGroup analyzePrivileges(Member member) {
    if (this.group != null) {
      return MembershipPathGroup.analyzePrivileges(this.group, member);
    }
    if (this.stem != null) {
      return MembershipPathGroup.analyzePrivileges(this.stem, member);
    }
    return MembershipPathGroup.analyzePrivileges(this.attributeDef, member);
  }

  /**
   * the groups of an allowed path the timeline is about: each group on it, and a composite's other factor if the
   * caller can READ it (like the UI)
   * @param membershipPath the path, allowed for the caller
   * @param callingSubject the caller
   * @param groupIds the group ids are added here
   */
  private void addTimelineGroupIds(MembershipPath membershipPath, Subject callingSubject, Set<String> groupIds) {
    boolean firstNode = true;
    for (MembershipPathNode membershipPathNode : membershipPath.getMembershipPathNodes()) {
      groupIds.add(membershipPathNode.getOwnerGroup().getId());

      // like the UI: the composite's other factor too, if the caller can READ it
      if (!firstNode && membershipPathNode.isComposite()) {
        Group otherFactor = membershipPathNode.getOtherFactor();
        if (otherFactor != null) {
          boolean canReadOtherFactor = false;
          try {
            canReadOtherFactor = otherFactor.canHavePrivilege(callingSubject, AccessPrivilege.READ.getName(), false);
          } catch (RuntimeException re) {
            // cannot tell: leave it out
            canReadOtherFactor = false;
          }
          if (canReadOtherFactor) {
            groupIds.add(otherFactor.getId());
          }
        }
      }
      firstNode = false;
    }
  }

  /**
   * convert an allowed membership path, applying the other factor visibility rule
   * @param membershipPath the path, allowed for the caller
   * @param everyEntity true if this is a path of EveryEntity
   * @param callingSubject the caller
   * @return the trace path
   */
  private MembershipTracePath convertPath(MembershipPath membershipPath, boolean everyEntity, Subject callingSubject) {
    MembershipTracePath tracePath = new MembershipTracePath();
    tracePath.membershipType = membershipPath.getMembershipType();
    tracePath.everyEntity = everyEntity;
    if (this.isPrivilegeTrace()) {
      tracePath.fields.addAll(membershipPath.getFields());
      tracePath.fieldsIncludingImplied.addAll(membershipPath.getFields());
      tracePath.fieldsIncludingImplied.addAll(membershipPath.getFieldsIncludingImplied());
    }

    // the member of each step's direct membership: the subject first, then the group before it on the path
    Subject currentSubject = everyEntity ? SubjectFinder.findAllSubject() : this.subject;
    boolean firstNode = true;
    for (MembershipPathNode membershipPathNode : GrouperUtil.nonNull(membershipPath.getMembershipPathNodes())) {
      MembershipTraceStep step = new MembershipTraceStep();
      step.group = membershipPathNode.getOwnerGroup();
      step.stem = membershipPathNode.getOwnerStem();
      step.attributeDef = membershipPathNode.getOwnerAttributeDef();
      step.privilege = membershipPathNode.getMembershipOwnerType() != null
          && membershipPathNode.getMembershipOwnerType() != MembershipOwnerType.list;

      // the privilege on a folder or attribute definition is the last step, there is nothing more to say about it
      if (step.group == null) {
        tracePath.steps.add(step);
        firstNode = false;
        continue;
      }

      // a script puts members directly in its group.  the marker is a group attribute read as root, so only
      // say so if the caller could read the group's attributes
      if (firstNode && !step.privilege
          && step.group.canHavePrivilege(callingSubject, AccessPrivilege.GROUP_ATTR_READ.getName(), false)
          && GrouperAbacScriptedGroup.internal_isScriptedGroup(step.group)) {
        step.scriptedGroup = true;
      }

      // the first group is the one the subject is directly in, a composite there is not how the path got in
      if (!firstNode && membershipPathNode.isComposite()) {
        step.composite = true;
        step.compositeType = membershipPathNode.getCompositeType();
        Group otherFactor = membershipPathNode.getOtherFactor();
        step.pathThroughLeftFactor = otherFactor != null
            && otherFactor.equals(membershipPathNode.getRightCompositeFactor());

        // the path's own factor is on the allowed path, the other one is shown only if the caller can VIEW it
        boolean canViewOtherFactor = false;
        if (otherFactor != null) {
          try {
            canViewOtherFactor = otherFactor.canHavePrivilege(callingSubject, AccessPrivilege.VIEW.getName(), false);
          } catch (RuntimeException re) {
            // cannot tell: do not show it
            canViewOtherFactor = false;
          }
        }
        if (canViewOtherFactor) {
          step.otherFactor = otherFactor;
        } else {
          step.otherFactorHidden = true;
        }
      }
      // the dates of the direct membership, like the UI trace screen.  a composite step has none.  the path is
      // allowed, so the caller can read this group
      if (!step.privilege && !step.composite) {
        Membership membership = MembershipFinder.findImmediateMembership(GrouperSession.staticGrouperSession(),
            step.group, currentSubject, false);
        if (membership != null) {
          step.immediateMembership = membership;
          step.enabledTime = membership.getEnabledTime();
          step.disabledTime = membership.getDisabledTime();
        }
      }
      currentSubject = step.group.toSubject();

      tracePath.steps.add(step);
      firstNode = false;
    }
    return tracePath;
  }
}
