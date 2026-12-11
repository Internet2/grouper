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
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.abac.GrouperAbacScriptedGroup;
import edu.internet2.middleware.grouper.exception.InsufficientPrivilegeException;
import edu.internet2.middleware.grouper.misc.CompositeType;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.subject.Subject;

/**
 * <pre>
 * Explain why a subject is a member of a group, or has a privilege on it: every visible path from the subject to
 * the group, through nested groups and composite factors.  Runs as the user of the current grouper
 * session, with the same rules as the UI trace screens:
 *
 *  - tracing members needs READ on the group, tracing a privilege needs ADMIN on the group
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
 *
 * new MembershipTrace().assignGroup(group).assignSubject(subject).trace().getPaths();
 * new MembershipTrace().assignGroup(group).assignSubject(subject).assignField(AccessPrivilege.UPDATE.getField()).trace();
 * </pre>
 * @author shilen
 */
public class MembershipTrace {

  /**
   * one step of a path: the subject (or the group before it on the path) is in this group
   */
  public static class MembershipTraceStep {

    /** the group of this step */
    private Group group;

    /** true if this step is the privilege on the traced group (last step of a privilege path), not a membership */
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
     * @return the group of this step
     */
    public Group getGroup() {
      return this.group;
    }

    /**
     * @return true if this step is the privilege on the traced group (last step of a privilege path), not a membership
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

  /** the subject to trace */
  private Subject subject;

  /** null or the members list to trace membership, or a group privilege list */
  private Field field;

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

  /**
   * @param theGroup the group to trace
   * @return this for chaining
   */
  public MembershipTrace assignGroup(Group theGroup) {
    this.group = theGroup;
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
   * @param theField null or the members list to trace membership, or a group privilege list (e.g. updaters)
   * @return this for chaining
   */
  public MembershipTrace assignField(Field theField) {
    this.field = theField;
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
    return this.field != null && !this.field.equals(Group.getDefaultList());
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
   * @throws InsufficientPrivilegeException if the caller cannot READ the group (membership) or ADMIN it (privilege)
   */
  public MembershipTrace trace() {

    if (this.group == null) {
      throw new RuntimeException("group is required");
    }
    if (this.subject == null) {
      throw new RuntimeException("subject is required");
    }
    if (this.field != null && !this.field.equals(Group.getDefaultList()) && !this.field.isGroupAccessField()) {
      throw new RuntimeException("field must be the members list or a group privilege: " + this.field.getName());
    }

    this.paths = new ArrayList<MembershipTracePath>();
    this.pathsHiddenCount = 0;
    this.pathsVisibleCount = 0;

    GrouperSession grouperSession = GrouperSession.staticGrouperSession();
    Subject callingSubject = grouperSession.getSubject();

    // the same rules as MembershipPathGroup: without these it returns no paths, which would look like no membership
    boolean privilegeTrace = this.isPrivilegeTrace();
    String privilegeNeeded = privilegeTrace ? AccessPrivilege.ADMIN.getName() : AccessPrivilege.READ.getName();
    if (!this.group.canHavePrivilege(callingSubject, privilegeNeeded, false)) {
      throw new InsufficientPrivilegeException("Tracing " + (privilegeTrace ? "privileges" : "memberships")
          + " needs " + privilegeNeeded.toUpperCase() + " on group: " + this.group.getName());
    }

    // the answer comes from Grouper's own check, the paths only explain it.  the caller is allowed to ask this:
    // READ lets them check membership, ADMIN lets them check privileges
    if (privilegeTrace) {
      this.hasMembership = this.group.canHavePrivilege(this.subject, this.field.getName(), false);
    } else {
      this.hasMembership = this.group.hasMember(this.subject);
    }

    Member member = MemberFinder.findBySubject(grouperSession, this.subject, false);

    List<MembershipPath> membershipPaths = new ArrayList<MembershipPath>();
    List<Boolean> membershipPathsEveryEntity = new ArrayList<Boolean>();

    if (member != null) {
      if (privilegeTrace) {
        // all access privileges, with the implied ones, then keep the paths that give the privilege asked for
        MembershipPathGroup membershipPathGroup = MembershipPathGroup.analyzePrivileges(this.group, member);
        for (MembershipPath membershipPath : GrouperUtil.nonNull(membershipPathGroup.getMembershipPaths())) {
          membershipPaths.add(membershipPath);
          membershipPathsEveryEntity.add(false);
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
        MembershipPathGroup membershipPathGroup = MembershipPathGroup.analyzePrivileges(this.group, everyEntityMember);
        for (MembershipPath membershipPath : GrouperUtil.nonNull(membershipPathGroup.getMembershipPaths())) {
          membershipPaths.add(membershipPath);
          membershipPathsEveryEntity.add(true);
        }
      }
    }

    for (int i = 0; i < membershipPaths.size(); i++) {
      MembershipPath membershipPath = membershipPaths.get(i);

      if (privilegeTrace && !membershipPath.getFields().contains(this.field)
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
    }

    return this;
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
      step.privilege = membershipPathNode.getMembershipOwnerType() == MembershipOwnerType.groupPrivilege;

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
