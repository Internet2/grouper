/**
 * 
 */
package edu.internet2.middleware.grouper.grouperUi.beans.ui;

import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.AttributeDefType;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.audit.AuditEntry;
import edu.internet2.middleware.grouper.audit.AuditTypeBuiltin;
import edu.internet2.middleware.grouper.entity.Entity;
import edu.internet2.middleware.grouper.entity.EntityFinder;
import edu.internet2.middleware.grouper.group.TypeOfGroup;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiAttributeDef;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiAttributeDefName;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiEntity;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiGroup;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiMember;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiPITGroup;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiPrivilege;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiStem;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiSubject;
import edu.internet2.middleware.grouper.membership.MembershipDateAudit;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.pit.PITGroup;
import edu.internet2.middleware.grouper.privs.Privilege;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.privs.StemViewAuthorization;
import edu.internet2.middleware.grouper.ui.util.GrouperUiConfig;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.subject.Subject;


/**
 * @author mchyzer
 *
 */
public class GuiAuditEntry {

  /**
   * duration in seconds
   * @return duration in seconds
   */
  public String getDurationLabel() {
    int millis = Math.round(this.auditEntry.getDurationMicroseconds()/1000);

    if (millis < 400) {
      return millis + " " + TextContainer.retrieveFromRequest().getText().get("groupAuditLogFilterColumnDurationMillis");
    }
    int seconds = millis / 1000;
    int tenths = (millis % 1000) / 100;
    return seconds + "." + tenths + " " + TextContainer.retrieveFromRequest().getText().get("groupAuditLogFilterColumnDurationSeconds");
    
  }
  
  /**
   * 
   * @param auditEntries
   * @param configMax
   * @param max
   * @return gui audit entries
   */
  public static Set<GuiAuditEntry> convertFromAuditEntries(Collection<AuditEntry> auditEntries) {
    return convertFromAuditEntries(auditEntries, null, -1);
  }

  /**
   * @param auditEntries
   * @param configMax
   * @param max
   * @return gui audit entries
   */
  public static Set<GuiAuditEntry> convertFromAuditEntries(Collection<AuditEntry> auditEntries, String configMax, int defaultMax) {
    Set<GuiAuditEntry> tempAuditEntries = new LinkedHashSet<GuiAuditEntry>();
    
    Integer max = null;
    
    if (!StringUtils.isBlank(configMax)) {
      max = GrouperUiConfig.retrieveConfig().propertyValueInt(configMax, defaultMax);
    }
    
    int count = 0;
    for (AuditEntry auditEntry : GrouperUtil.nonNull(auditEntries)) {
      tempAuditEntries.add(new GuiAuditEntry(auditEntry));
      if (max != null && ++count >= max) {
        break;
      }
    }
    
    return tempAuditEntries;
    
  }

  
  /** gui attribute def */
  private GuiAttributeDef guiAttributeDef;
  
  /**
   * gui attribute def
   * @return gui attribute def
   */
  public GuiAttributeDef getGuiAttributeDef() {
    return this.guiAttributeDef;
  }

  /**
   * gui attribute def
   * @param guiAttributeDef1
   */
  public void setGuiAttributeDef(GuiAttributeDef guiAttributeDef1) {
    this.guiAttributeDef = guiAttributeDef1;
  }

  /**
   * gui attribute def name for the audit if applicable
   */
  private GuiAttributeDefName guiAttributeDefName;
  
  
  
  /**
   * gui attribute def name for the audit if applicable
   * @return attr def name
   */
  public GuiAttributeDefName getGuiAttributeDefName() {
    return this.guiAttributeDefName;
  }

  /**
   * gui attribute def name for the audit if applicable
   * @param guiAttributeDefName1
   */
  public void setGuiAttributeDefName(GuiAttributeDefName guiAttributeDefName1) {
    this.guiAttributeDefName = guiAttributeDefName1;
  }

  /**
   * gui group for the audit if applicable
   */
  private GuiGroup guiGroup;
  
  /**
   * gui pit group for the audit if applicable
   */
  private GuiPITGroup guiPITGroup;


  /**
   * gui entity for the audit if applicable
   */
  private GuiEntity guiEntity;
  
  /**
   * gui entity for the audit if applicable
   * @return entity
   */
  public GuiEntity getGuiEntity() {
    return this.guiEntity;
  }

  /**
   * gui entity for the audit if applicable
   * @param guiEntity1
   */
  public void setGuiEntity(GuiEntity guiEntity1) {
    this.guiEntity = guiEntity1;
  }

  /**
   * gui privilege
   */
  private GuiPrivilege guiPrivilege;

  /**
   * gui privilege
   * @return privilege
   */
  public GuiPrivilege getGuiPrivilege() {
    return this.guiPrivilege;
  }

  /**
   * gui privilege
   * @param guiPrivilege1
   */
  public void setGuiPrivilege(GuiPrivilege guiPrivilege1) {
    this.guiPrivilege = guiPrivilege1;
  }

  /**
   * gui stem for the audit if applicable
   */
  private GuiStem guiStem;

  /**
   * gui stem for the audit if applicable
   * @return stem
   */
  public GuiStem getGuiStem() {
    return this.guiStem;
  }

  /**
   * gui stem for the audit if applicable
   * @param guiStem1
   */
  public void setGuiStem(GuiStem guiStem1) {
    this.guiStem = guiStem1;
  }

  /**
   * gui pit group for the audit if applicable
   * @return the gui pit group
   */
  public GuiPITGroup getGuiPITGroup() {
    return this.guiPITGroup;
  }
  
  /**
   * gui group for the audit if applicable
   * @return the gui group
   */
  public GuiGroup getGuiGroup() {
    return this.guiGroup;
  }

  /**
   * gui group for the audit if applicable
   * @param guiGroup1
   */
  public void setGuiGroup(GuiGroup guiGroup1) {
    this.guiGroup = guiGroup1;
  }
  
  /**
   * gui pit group for the audit if applicable
   * @param guiPITGroup1
   */
  public void setGuiPITGroup(GuiPITGroup guiPITGroup1) {
    this.guiPITGroup = guiPITGroup1;
  }

  /**
   * gui member for the audit if applicable
   * @return the member
   */
  public GuiMember getGuiMember() {
    return this.guiMember;
  }

  /**
   * gui member for the audit if applicable
   * @param guiMember1
   */
  public void setGuiMember(GuiMember guiMember1) {
    this.guiMember = guiMember1;
  }

  /**
   * gui member for the audit if applicable
   */
  private GuiMember guiMember;
  
  /**
   * export size for the audit
   */
  private int exportSize;
  
  /**
   * file name for import and export
   */
  private String file;
  
  /**
   * action when permission is added to role
   */
  private String action;
  
  /**
   * action when permission is added to role, HTML escaped since the audits_* text templates
   * print it into the audit line as markup (the stored value is not trusted)
   * @return the escaped action
   */
  public String getAction() {
    return GrouperUtil.xmlEscape(action);
  }

  /**
   * action when permission is added to role
   * @param action
   */
  public void setAction(String action) {
    this.action = action;
  }


  private int importTotalAdded;
  
  private int importTotalDeleted;
  
  /**
   * default constructor
   */
  public GuiAuditEntry() {
    
  }
  
  /**
   * 
   * @param theAuditEntry
   */
  public GuiAuditEntry(AuditEntry theAuditEntry) {
    this.auditEntry = theAuditEntry;
  }

  /**
   * get the gui subject who performed this action
   * default to the act as id, and if null, then the logged in id
   */
  private GuiSubject guiSubjectPerformedAction;
  
  /**
   * get the gui subject who performed this action
   * default to the act as id, and if null, then the logged in id
   * @return the gui subject
   */
  public GuiSubject getGuiSubjectPerformedAction() {

    if (this.guiSubjectPerformedAction == null) {
      String memberId = this.auditEntry.getActAsMemberId();
      if (StringUtils.isBlank(memberId)) {
        memberId = this.auditEntry.getLoggedInMemberId();
      }
      if (!StringUtils.isBlank(memberId)) {
        Member member = MemberFinder.findByUuid(GrouperSession.staticGrouperSession(),
            memberId, false);
        Subject subject = member == null ? null : member.getSubject();
        this.guiSubjectPerformedAction = new GuiSubject(subject);
      }
    }
    
    return this.guiSubjectPerformedAction;
    
  }

  /**
   * try to get a friendly label for engine from the externalized text file
   * @return engine
   */
  public String getGrouperEngineLabel() {
    String engine = this.auditEntry.getGrouperEngine();
    
    if (StringUtils.isBlank(engine)) {
      return null;
    }
    
    String engineLabel = TextContainer.textOrNull("auditLogEngine_" + engine);
    
    return StringUtils.defaultString(engineLabel, engine);
  }
  
  /**
   * audit date string, format based on ui property uiV2.audit.dateFormat
   * @return formatted audit entry date
   */
  public String getGuiDate() {
    String dateFormat = GrouperUiConfig.retrieveConfig().propertyValueString("uiV2.audit.dateFormat", "yyyy/MM/dd h:mm aa");
    SimpleDateFormat guiDateFormat = new SimpleDateFormat(dateFormat);

    return guiDateFormat.format(this.auditEntry.getCreatedOn());
  }
  
  /**
   * audit date string, format based on ui property uiV2.audit.dateFormatWithSeconds
   * @return formatted audit entry date
   */
  public String getGuiDateWithSeconds() {
    String dateFormat = GrouperUiConfig.retrieveConfig().propertyValueString("uiV2.audit.dateFormatWithSeconds", "yyyy/MM/dd h:mm:ss aa");
    SimpleDateFormat guiDateFormat = new SimpleDateFormat(dateFormat);

    return guiDateFormat.format(this.auditEntry.getCreatedOn());
  }
  
  /**
   * format a time (millis since 1970) from an audit entry for the screen, like the audit date
   * @param millis
   * @return the formatted time, or the "none" text if null
   */
  private static String formatAuditTime(Long millis) {
    if (millis == null) {
      return TextContainer.retrieveFromRequest().getText().get("auditsMembershipDateNone");
    }
    String dateFormat = GrouperUiConfig.retrieveConfig().propertyValueString("uiV2.audit.dateFormat", "yyyy/MM/dd h:mm aa");
    return new SimpleDateFormat(dateFormat).format(new Date(millis));
  }

  /** membership start date for the audit line text, set in membershipDatesAuditLine() */
  private String membershipEnabledTimeLabel;

  /** membership end date for the audit line text, set in membershipDatesAuditLine() */
  private String membershipDisabledTimeLabel;

  /** membership start date before the change for the audit line text, set in membershipDatesAuditLine() */
  private String membershipEnabledTimeOldLabel;

  /** membership end date before the change for the audit line text, set in membershipDatesAuditLine() */
  private String membershipDisabledTimeOldLabel;

  /**
   * membership start date for the audit line text
   * @return the formatted date
   */
  public String getMembershipEnabledTimeLabel() {
    return this.membershipEnabledTimeLabel;
  }

  /**
   * membership end date for the audit line text
   * @return the formatted date
   */
  public String getMembershipDisabledTimeLabel() {
    return this.membershipDisabledTimeLabel;
  }

  /**
   * membership start date before the change for the audit line text
   * @return the formatted date
   */
  public String getMembershipEnabledTimeOldLabel() {
    return this.membershipEnabledTimeOldLabel;
  }

  /**
   * membership end date before the change for the audit line text
   * @return the formatted date
   */
  public String getMembershipDisabledTimeOldLabel() {
    return this.membershipDisabledTimeOldLabel;
  }

  /**
   * the start and end dates recorded on a group membership audit entry, to add to the audit line.
   * Entries written before the dates were recorded have none, and get nothing added
   * @param isUpdate true for an update: show the dates that changed, old and new.  false for an
   * add or delete: show the dates the membership had
   * @return the text to append, starting with a space, or empty
   */
  private String membershipDatesAuditLine(boolean isUpdate) {
    Long enabledTime = this.auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_ENABLED_TIME);
    Long disabledTime = this.auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME);
    this.membershipEnabledTimeLabel = formatAuditTime(enabledTime);
    this.membershipDisabledTimeLabel = formatAuditTime(disabledTime);

    StringBuilder result = new StringBuilder();
    if (isUpdate) {
      Long enabledTimeOld = this.auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_ENABLED_TIME_OLD);
      Long disabledTimeOld = this.auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME_OLD);
      this.membershipEnabledTimeOldLabel = formatAuditTime(enabledTimeOld);
      this.membershipDisabledTimeOldLabel = formatAuditTime(disabledTimeOld);
      if (!GrouperUtil.equals(enabledTimeOld, enabledTime)) {
        result.append(" ").append(TextContainer.retrieveFromRequest().getText().get("auditsMembershipStartDateChanged"));
      }
      if (!GrouperUtil.equals(disabledTimeOld, disabledTime)) {
        result.append(" ").append(TextContainer.retrieveFromRequest().getText().get("auditsMembershipEndDateChanged"));
      }
    } else {
      if (enabledTime != null) {
        result.append(" ").append(TextContainer.retrieveFromRequest().getText().get("auditsMembershipStartDate"));
      }
      if (disabledTime != null) {
        result.append(" ").append(TextContainer.retrieveFromRequest().getText().get("auditsMembershipEndDate"));
      }
    }
    return result.toString();
  }

  /**
   * underlying audit entry
   */
  private AuditEntry auditEntry;
  
  /** logger */
  protected static final Log LOG = edu.internet2.middleware.grouper.util.GrouperUtil.getLog(GuiAuditEntry.class);

  /**
   * underlying audit entry
   * @return audit
   */
  public AuditEntry getAuditEntry() {
    // the extended audit view and the audit CSV export print the stored description, which for an
    // attribute value update lists the old and new values.  If the viewer cannot read the attribute,
    // drop that part (in memory only, this display copy of the row is never saved)
    if (this.auditEntry != null && this.getAuditTypeBuiltin() == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_VALUE_UPDATE
        && !this.isAttributeValueReadable()) {
      this.auditEntry.setDescription("Updated attribute assignment value");
    }
    return this.auditEntry;
  }

  /**
   * null until computed: for an attribute value audit row, if the viewer may read the attribute
   * definition (ATTR_READ) and so see the value
   */
  private Boolean attributeValueReadable = null;

  /**
   * for an attribute value add / update / delete row, see if the user looking at the audit may read
   * the attribute definition (ATTR_READ), computed once per row.  Other rows are not restricted here
   * @return true if the value may be shown
   */
  private boolean isAttributeValueReadable() {
    if (this.attributeValueReadable == null) {
      AuditTypeBuiltin theAuditTypeBuiltin = this.getAuditTypeBuiltin();
      if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_VALUE_ADD
          || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_VALUE_DELETE
          || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_VALUE_UPDATE) {
        this.attributeValueReadable = GuiAuditEntryAttributeValueAccess.canReadValue(
            this.auditEntry.retrieveStringValue("attributeDefNameId"), auditViewerSubject());
      } else {
        this.attributeValueReadable = true;
      }
    }
    return this.attributeValueReadable;
  }

  /**
   * underlying audit entry
   * @param auditEntry1
   */
  public void setAuditEntry(AuditEntry auditEntry1) {
    this.auditEntry = auditEntry1;
  }
  
  /**
   * enum for this audit category and action
   */
  private AuditTypeBuiltin auditTypeBuiltin = null;

  private String attributeValue;
  
  
  public String getAttributeValue() {
    return attributeValue;
  }

  /**
   * enum for this audit category and action
   * @return enum
   */
  private AuditTypeBuiltin getAuditTypeBuiltin() {
    if (this.auditTypeBuiltin == null) {
      this.auditTypeBuiltin = AuditTypeBuiltin.valueOfIgnoreCase(this.auditEntry.getAuditType().getAuditCategory(), 
          this.auditEntry.getAuditType().getActionName(), false);
      
    }
    return this.auditTypeBuiltin;
  }
  
  /**
   * convert the audit to an audit line for screen
   * @return the audit line
   */
  public String getAuditLine() {

    String actionName = this.auditEntry.getAuditType().getActionName();
    String category = this.auditEntry.getAuditType().getAuditCategory();
    
    AuditTypeBuiltin theAuditTypeBuiltin = this.getAuditTypeBuiltin();
    
    if (theAuditTypeBuiltin == null) {
      LOG.error("Cant find audit builtin for category: " + category + " and action: " + actionName);
      return TextContainer.retrieveFromRequest().getText().get("auditsUndefinedAction");
    }
    
    //set this so it can be accessed from text
    GrouperRequestContainer.retrieveFromRequestOrCreate().setGuiAuditEntry(this);
    
    try {
    
      switch (theAuditTypeBuiltin) {
        
        case GROUP_ATTESTATION_ADD:
          
          this.setupGroup();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ATTESTATION_ADD");

        case GROUP_ATTESTATION_DELETE:
          
          this.setupGroup();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ATTESTATION_DELETE");

        case GROUP_DEPROVISIONING_UPDATE_LAST_CERTIFIED_DATE:
          
          this.setupGroup();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_DEPROVISIONING_UPDATE_LAST_CERTIFIED_DATE");

        case GROUP_DEPROVISIONING_CLEAR_LAST_CERTIFIED_DATE:
          
          this.setupGroup();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_DEPROVISIONING_CLEAR_LAST_CERTIFIED_DATE");

        case GROUP_ATTESTATION_UPDATE:
          
          this.setupGroup();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ATTESTATION_UPDATE");

        case GROUP_ATTESTATION_UPDATE_LAST_CERTIFIED_DATE:
          
          this.setupGroup();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ATTESTATION_UPDATE_LAST_CERTIFIED_DATE");

        case STEM_ATTESTATION_UPDATE_LAST_CERTIFIED_DATE:
          
          this.setupStem();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_ATTESTATION_UPDATE_LAST_CERTIFIED_DATE");

        case GROUP_ATTESTATION_CLEAR_LAST_CERTIFIED_DATE:
          
          this.setupGroup();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ATTESTATION_CLEAR_LAST_CERTIFIED_DATE");

        case STEM_ATTESTATION_ADD:
          
          this.setupStem();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_ATTESTATION_ADD");

        case STEM_ATTESTATION_DELETE:
          
          this.setupStem();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_ATTESTATION_DELETE");

        case STEM_ATTESTATION_UPDATE:

          this.setupStem();

          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_ATTESTATION_UPDATE");

        case STEM_DEPROVISIONING_UPDATE_LAST_CERTIFIED_DATE:

          this.setupStem();

          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_DEPROVISIONING_UPDATE_LAST_CERTIFIED_DATE");

        case STEM_DEPROVISIONING_CLEAR_LAST_CERTIFIED_DATE:

          this.setupStem();

          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_DEPROVISIONING_CLEAR_LAST_CERTIFIED_DATE");

        case ATTRIBUTE_ASSIGN_ANYMSHIP_ADD:
          
          this.setupMember();
          this.setupAttributeDefName();
          
          this.setupGroup();
          if (this.getGuiAttributeDefName() != null && this.getGuiGroup() != null && this.getGuiGroup().getGroup() != null && this.getGuiGroup().getGroup().getTypeOfGroup() == TypeOfGroup.role &&
              AttributeDefType.perm == this.getGuiAttributeDefName().getAttributeDefName().getAttributeDef().getAttributeDefType()) {
            this.setupAction();
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ANYMSHIP_ADD_ROLE");
          } else {
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ANYMSHIP_ADD");
          }
          
        case MEMBER_DEPROVISIONING:
          
          this.setupMember();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_MEMBER_DEPROVISIONING");
          
        case ATTRIBUTE_ASSIGN_ANYMSHIP_DELETE:
        
          this.setupMember();
          this.setupAttributeDefName();
          
          this.setupGroup();
          if (this.getGuiAttributeDefName() != null && this.getGuiGroup() != null && this.getGuiGroup().getGroup() != null && this.getGuiGroup().getGroup().getTypeOfGroup() == TypeOfGroup.role &&
              AttributeDefType.perm == this.getGuiAttributeDefName().getAttributeDefName().getAttributeDef().getAttributeDefType()) {
            this.setupAction();
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ANYMSHIP_DELETE_ROLE");
          } else {
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ANYMSHIP_DELETE");
          }
                  
        case ATTRIBUTE_ASSIGN_ANYMSHIP_UPDATE:
          
          this.setupMember();
          this.setupAttributeDefName();
          
          this.setupGroup();
          if (this.getGuiAttributeDefName() != null && this.getGuiGroup() != null && this.getGuiGroup().getGroup() != null && this.getGuiGroup().getGroup().getTypeOfGroup() == TypeOfGroup.role &&
              AttributeDefType.perm == this.getGuiAttributeDefName().getAttributeDefName().getAttributeDef().getAttributeDefType()) {
            this.setupAction();
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ANYMSHIP_UPDATE_ROLE");
          } else {
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ANYMSHIP_UPDATE");
          }
        
        case ATTRIBUTE_ASSIGN_ASSIGN_ADD:
          
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ASSIGN_ADD");
        
        case ATTRIBUTE_ASSIGN_ASSIGN_DELETE:
          
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ASSIGN_DELETE");
        
        case ATTRIBUTE_ASSIGN_ASSIGN_UPDATE:
          
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ASSIGN_UPDATE");
        
        case ATTR_DEPROVISIONING_UPDATE_LAST_CERTIFIED_DATE:
          
          this.setupAttributeDefName();
          this.setupAttributeDef();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTR_DEPROVISIONING_UPDATE_LAST_CERTIFIED_DATE");
        
        case ATTR_DEPROVISIONING_CLEAR_LAST_CERTIFIED_DATE:
          
          this.setupAttributeDef();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTR_DEPROVISIONING_CLEAR_LAST_CERTIFIED_DATE");
        
        case ATTRIBUTE_ASSIGN_ATTRDEF_ADD:
          
          this.setupAttributeDef();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ATTRDEF_ADD");
        
        case ATTRIBUTE_ASSIGN_ATTRDEF_DELETE:
          
          this.setupAttributeDefName();
          this.setupAttributeDef();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ATTRDEF_DELETE");
        
        case ATTRIBUTE_ASSIGN_ATTRDEF_UPDATE:
          
          this.setupAttributeDefName();
          this.setupAttributeDef();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ATTRDEF_UPDATE");
        
        case ATTRIBUTE_ASSIGN_GROUP_ADD:
          
          this.setupAttributeDefName();
          this.setupGroup();
          
          if (this.getGuiAttributeDefName() != null && this.getGuiGroup() != null && this.getGuiGroup().getGroup() != null && this.getGuiGroup().getGroup().getTypeOfGroup() == TypeOfGroup.role && 
              AttributeDefType.perm == this.getGuiAttributeDefName().getAttributeDefName().getAttributeDef().getAttributeDefType()) {
            this.setupAction();
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ROLE_ADD");
          } else {
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_GROUP_ADD");
          }
          
        case ATTRIBUTE_ASSIGN_GROUP_DELETE:
          
          this.setupAttributeDefName();
          this.setupGroup();
          
          if (this.getGuiAttributeDefName() != null && this.getGuiGroup() != null && this.getGuiGroup().getGroup() != null && this.getGuiGroup().getGroup().getTypeOfGroup() == TypeOfGroup.role && 
              AttributeDefType.perm == this.getGuiAttributeDefName().getAttributeDefName().getAttributeDef().getAttributeDefType()) {
            this.setupAction();
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ROLE_DELETE");
          } else {
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_GROUP_DELETE");
          }
        
        case ATTRIBUTE_ASSIGN_GROUP_UPDATE:
          
          this.setupAttributeDefName();
          this.setupGroup();
          
          if (this.getGuiAttributeDefName() != null && this.getGuiGroup() != null && this.getGuiGroup().getGroup() != null && this.getGuiGroup().getGroup().getTypeOfGroup() == TypeOfGroup.role && 
              AttributeDefType.perm == this.getGuiAttributeDefName().getAttributeDefName().getAttributeDef().getAttributeDefType()) {
            this.setupAction();
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_ROLE_UPDATE");
          } else {
            return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_GROUP_UPDATE");
          }
        
        case ATTRIBUTE_ASSIGN_IMMMSHIP_ADD:
  
          this.setupMember();
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_IMMMSHIP_ADD");
  
          
        case ATTRIBUTE_ASSIGN_IMMMSHIP_DELETE:
  
          this.setupMember();
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_IMMMSHIP_DELETE");
  
        case ATTRIBUTE_ASSIGN_IMMMSHIP_UPDATE:
          
          this.setupMember();
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_IMMMSHIP_UPDATE");
        
        case ATTRIBUTE_ASSIGN_MEMBER_ADD:
          
          this.setupMember();
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_MEMBER_ADD");
        
        case ATTRIBUTE_ASSIGN_MEMBER_DELETE:
          
          this.setupMember();
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_MEMBER_DELETE");
        
        case ATTRIBUTE_ASSIGN_MEMBER_UPDATE:
          
          this.setupMember();
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_MEMBER_UPDATE");
        
        case ATTRIBUTE_ASSIGN_STEM_ADD:
          
          this.setupStem();
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_STEM_ADD");
        
        case ATTRIBUTE_ASSIGN_STEM_DELETE:
          
          this.setupStem();
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_STEM_DELETE");
        
        case ATTRIBUTE_ASSIGN_STEM_UPDATE:
          
          this.setupStem();
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_STEM_UPDATE");
        
        case ATTRIBUTE_ASSIGN_VALUE_ADD:
          
          this.setupAttributeDefName();
          this.setupAttributeValue();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_VALUE_ADD");
        
        case ATTRIBUTE_ASSIGN_VALUE_DELETE:
          
          this.setupAttributeDefName();
          this.setupAttributeValue();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_VALUE_DELETE");
        
        case ATTRIBUTE_ASSIGN_VALUE_UPDATE:
          
          this.setupAttributeDefName();
          this.setupAttributeValue();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_ASSIGN_VALUE_UPDATE");
        
        case ATTRIBUTE_DEF_ADD:
          
          this.setupAttributeDef();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_DEF_ADD");
        
        case ATTRIBUTE_DEF_DELETE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_DEF_DELETE");
        
        case ATTRIBUTE_DEF_NAME_ADD:
          
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_DEF_NAME_ADD");
        
        case ATTRIBUTE_DEF_NAME_DELETE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_DEF_NAME_DELETE");
        
        case ATTRIBUTE_DEF_NAME_UPDATE:
          
          this.setupAttributeDefName();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_DEF_NAME_UPDATE");
        
        case ATTRIBUTE_DEF_UPDATE:
          
          this.setupAttributeDef();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ATTRIBUTE_DEF_UPDATE");

        case ENTITY_ADD:
          
          this.setupEntity();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ENTITY_ADD");
        
        case ENTITY_DELETE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ENTITY_DELETE");
        
        case ENTITY_UPDATE:
          
          this.setupEntity();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_ENTITY_UPDATE");
        
        case EXTERNAL_SUBJ_ATTR_ADD:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJ_ATTR_ADD");
        
        case EXTERNAL_SUBJ_ATTR_DELETE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJ_ATTR_DELETE");
        
        case EXTERNAL_SUBJ_ATTR_UPDATE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJ_ATTR_UPDATE");
        
        case EXTERNAL_SUBJECT_ADD:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJECT_ADD");
        
        case EXTERNAL_SUBJECT_DELETE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJECT_DELETE");
        
        case EXTERNAL_SUBJECT_INVITE_EMAIL:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJECT_INVITE_EMAIL");
        
        case EXTERNAL_SUBJECT_INVITE_IDENTIFIER:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJECT_INVITE_IDENTIFIER");
        
        case EXTERNAL_SUBJECT_REGISTER_ADD:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJECT_REGISTER_ADD");
        
        case EXTERNAL_SUBJECT_REGISTER_DELETE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJECT_REGISTER_DELETE");
        
        case EXTERNAL_SUBJECT_REGISTER_UPDATE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJECT_REGISTER_UPDATE");
        
        case EXTERNAL_SUBJECT_UPDATE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_EXTERNAL_SUBJECT_UPDATE");
        
        case GROUP_ADD:
          
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ADD");
  
        case GROUP_ATTRIBUTE_ADD:
          
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ATTRIBUTE_ADD");
        
        case GROUP_ATTRIBUTE_DELETE:
          
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ATTRIBUTE_DELETE");
        
        case GROUP_ATTRIBUTE_UPDATE:
          
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ATTRIBUTE_UPDATE");
        
        case GROUP_COMPOSITE_ADD:
          
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_COMPOSITE_ADD");
        
        case GROUP_COMPOSITE_DELETE:
          
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_COMPOSITE_DELETE");
        
        case GROUP_COMPOSITE_UPDATE:
          
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_COMPOSITE_UPDATE");
        
        case GROUP_COPY:
          
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_COPY");
        
        case GROUP_DELETE:
  
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_DELETE");
                
        case GROUP_FIELD_ADD:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_FIELD_ADD");
        
        case GROUP_FIELD_DELETE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_FIELD_DELETE");
        
        case GROUP_FIELD_UPDATE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_FIELD_UPDATE");
        
        case GROUP_MOVE:
          
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_MOVE");
        
        case GROUP_TYPE_ADD:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_TYPE_ADD");
        
        case GROUP_TYPE_ASSIGN:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_TYPE_ASSIGN");
        
        case GROUP_TYPE_DELETE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_TYPE_DELETE");
        
        case GROUP_TYPE_UNASSIGN:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_TYPE_UNASSIGN");
        
        case GROUP_TYPE_UPDATE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_TYPE_UPDATE");
        
        case GROUP_UPDATE:
  
          this.setupGroup();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_UPDATE");
          
        case MEMBER_CHANGE_SUBJECT:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_MEMBER_CHANGE_SUBJECT");
        
        case MEMBERSHIP_GROUP_ADD:
          
          this.setupGroup();
          
          this.setupMember();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_MEMBERSHIP_GROUP_ADD") + this.membershipDatesAuditLine(false);
          
          // <%-- <strong>Added</strong> <a href="#">John Smith</a> as a member of 
          // the&nbsp;<a href="#" rel="tooltip" data-html="true" data-delay-show='200' 
          // data-placement="right" title="&lt;strong&gt;FOLDER:&lt;/strong&gt;&lt;br 
          // /&gt;Full : Path : To : The : Entity&lt;br /&gt;&lt;br /&gt;This is the 
          // description for this entity. Lorem ipsum dolor sit amet, consectetur 
          // adipisicing elit, sed do eiusmod tempor incididunt ut labore et dolore magna aliqua.">Editors</a>&nbsp;group. --%>
  
          
        case MEMBERSHIP_GROUP_DELETE:
          
          this.setupGroup();
          
          this.setupMember();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_MEMBERSHIP_GROUP_DELETE") + this.membershipDatesAuditLine(false);
        
        case MEMBERSHIP_GROUP_UPDATE:
          
          this.setupGroup();
          
          this.setupMember();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_MEMBERSHIP_GROUP_UPDATE") + this.membershipDatesAuditLine(true);
          
        case MEMBERSHIP_GROUP_EXPORT:
        	
        	this.setupGroup();
        	this.setupExportProperties();
        	return TextContainer.retrieveFromRequest().getText().get("audits_MEMBERSHIP_GROUP_EXPORT");
        	
        case MEMBERSHIP_GROUP_IMPORT:
        	this.setupGroup();
        	this.setupImportProperties();
        	return TextContainer.retrieveFromRequest().getText().get("audits_MEMBERSHIP_GROUP_IMPORT");
        	
        case PRIVILEGE_GROUP_ADD:
          
          this.setupGroup();
          this.setupMember();
          this.setupPrivilege();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_PRIVILEGE_GROUP_ADD");
          
        case PRIVILEGE_GROUP_DELETE:
          
          this.setupGroup();
          this.setupMember();
          this.setupPrivilege();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_PRIVILEGE_GROUP_DELETE");
          
        case PRIVILEGE_GROUP_UPDATE:
          
          this.setupGroup();
          this.setupMember();
          this.setupPrivilege();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_PRIVILEGE_GROUP_UPDATE");
          
        case PRIVILEGE_STEM_ADD:
          
          this.setupStem();
          this.setupMember();
          this.setupPrivilege();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_PRIVILEGE_STEM_ADD");
  
        case PRIVILEGE_STEM_DELETE:
          
          this.setupStem();
          this.setupMember();
          this.setupPrivilege();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_PRIVILEGE_STEM_DELETE");
        
        case PRIVILEGE_STEM_UPDATE:
          
          this.setupStem();
          this.setupMember();
          this.setupPrivilege();
            
          return TextContainer.retrieveFromRequest().getText().get("audits_PRIVILEGE_STEM_UPDATE");
        
        case STEM_ADD:
  
          this.setupStem();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_ADD");
        
        case STEM_COPY:
          
          this.setupStem();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_COPY");
        
        case STEM_DELETE:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_DELETE");
        
        case STEM_MOVE:
          
          this.setupStem();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_MOVE");
        
        case STEM_UPDATE:
          
          this.setupStem();
          
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_UPDATE");
        
        case XML_IMPORT:
          
          return TextContainer.retrieveFromRequest().getText().get("audits_XML_IMPORT");
        
        case CONFIGURATION_ADD:
          
          return StringUtils.replaceOnce(GrouperUtil.xmlEscape(GrouperUtil.abbreviate(this.auditEntry.getDescription(), 500)), "Add", "<b>Added</b>");
          
        case CONFIGURATION_DELETE:

          return StringUtils.replaceOnce(GrouperUtil.xmlEscape(GrouperUtil.abbreviate(this.auditEntry.getDescription(), 500)), "Delete", "<b>Deleted</b>");

        case CONFIGURATION_UPDATE:
 
          return StringUtils.replaceOnce(GrouperUtil.xmlEscape(GrouperUtil.abbreviate(this.auditEntry.getDescription(), 500)), "Update", "<b>Added</b>");
  
        case USDU_MEMBER_DELETE:
          return TextContainer.retrieveFromRequest().getText().get("audits_USDU_DELETE_MEMBER");
          
        case PROVISIONER_SYNC_RUN_GROUP:
          this.setupGroup();
          return TextContainer.retrieveFromRequest().getText().get("audits_PROVISIONER_SYNC_RUN_GROUP");
        
        case PROVISIONER_SYNC_RUN_MEMBER:
          this.setupMember();
          return TextContainer.retrieveFromRequest().getText().get("audits_PROVISIONER_SYNC_RUN_MEMBER");

        case PROVISIONER_SYNC_RUN_MEMBERSHIP:
          this.setupGroup();
          this.setupMember();
          return TextContainer.retrieveFromRequest().getText().get("audits_PROVISIONER_SYNC_RUN_MEMBERSHIP");
          
        case PROVISIONER_SYNC_RUN:
          return TextContainer.retrieveFromRequest().getText().get("audits_PROVISIONER_SYNC_RUN");

        case GROUP_DELETE_ALL_MEMBERSHIPS:
          this.setupGroup();
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_DELETE_ALL_MEMBERSHIPS");

        case GROUP_DISABLE:
          this.setupGroup();
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_DISABLE");
          
        case GROUP_ENABLE:
          this.setupGroup();
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_ENABLE");
          
        case GROUP_REPORT_CONFIG_ADD:
          this.setupGroup();
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_REPORT_CONFIG_ADD");
          
        case GROUP_REPORT_CONFIG_DELETE:
          this.setupGroup();
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_REPORT_CONFIG_DELETE");
          
        case GROUP_REPORT_CONFIG_UPDATE:
          this.setupGroup();
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_REPORT_CONFIG_UPDATE");
          
        case GROUP_REPORT_DOWNLONAD:
          this.setupGroup();
          return TextContainer.retrieveFromRequest().getText().get("audits_GROUP_REPORT_DOWNLONAD");
          
        case GSH_TEMPLATE_ADD:
          return TextContainer.retrieveFromRequest().getText().get("audits_GSH_TEMPLATE_ADD");
          
        case GSH_TEMPLATE_DELETE:
          return TextContainer.retrieveFromRequest().getText().get("audits_GSH_TEMPLATE_DELETE");
          
        case GSH_TEMPLATE_EXEC:
          return TextContainer.retrieveFromRequest().getText().get("audits_GSH_TEMPLATE_EXEC");
          
        case GSH_TEMPLATE_TEST:
          return TextContainer.retrieveFromRequest().getText().get("audits_GSH_TEMPLATE_TEST");
          
        case GSH_TEMPLATE_UPDATE:
          return TextContainer.retrieveFromRequest().getText().get("audits_GSH_TEMPLATE_UPDATE");
          
        case PRIVILEGE_ATTRIBUTE_DEF_ADD:
          this.setupAttributeDef();
          this.setupMember();
          this.setupPrivilege();

          return TextContainer.retrieveFromRequest().getText().get("audits_PRIVILEGE_ATTRIBUTE_DEF_ADD");
          
        case PRIVILEGE_ATTRIBUTE_DEF_DELETE:
          
          this.setupAttributeDef();
          this.setupMember();
          this.setupPrivilege();

          return TextContainer.retrieveFromRequest().getText().get("audits_PRIVILEGE_ATTRIBUTE_DEF_DELETE");
          
        case PRIVILEGE_ATTRIBUTE_DEF_UPDATE:
          
          this.setupAttributeDef();
          this.setupMember();
          this.setupPrivilege();

          return TextContainer.retrieveFromRequest().getText().get("audits_PRIVILEGE_ATTRIBUTE_DEF_UPDATE");          
          
        case STEM_REPORT_CONFIG_ADD:
          this.setupStem();
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_REPORT_CONFIG_ADD");          
          
        case STEM_REPORT_CONFIG_DELETE:
          this.setupStem();
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_REPORT_CONFIG_DELETE");          
          
        case STEM_REPORT_CONFIG_UPDATE:
          this.setupStem();
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_REPORT_CONFIG_UPDATE");          
          
        case STEM_REPORT_DOWNLONAD:
          this.setupStem();
          return TextContainer.retrieveFromRequest().getText().get("audits_STEM_REPORT_DOWNLONAD");          
          
        case JEXL_TEST_EXEC:
          return TextContainer.retrieveFromRequest().getText().get("audits_JEXL_SCRIPT_EXECUTE");

        case OAUTH_CLIENT_REGISTER:
          this.setupMember();
          return TextContainer.retrieveFromRequest().getText().get("audits_OAUTH_CLIENT_REGISTER");

        case OAUTH_CONSENT_APPROVE:
          this.setupMember();
          return TextContainer.retrieveFromRequest().getText().get("audits_OAUTH_CONSENT_APPROVE");

        case OAUTH_TOKEN_ISSUE:
          this.setupMember();
          return TextContainer.retrieveFromRequest().getText().get("audits_OAUTH_TOKEN_ISSUE");

        default:
          LOG.error("Cant find audit builtin for category: " + category + " and action: " + actionName);
          return GrouperUtil.xmlEscape(GrouperUtil.abbreviate(this.auditEntry.getDescription(), 500));
          
      }
    } catch (RuntimeException re) {
      LOG.error("Problem displaying audit for category: " + category + " and action: " + actionName, re);
    }
    if (actionName != null) {
      return category + " - " + actionName;
    }

    LOG.error("Cant find audit builtin for category: " + category + " and action: " + actionName);
    return TextContainer.retrieveFromRequest().getText().get("auditsUndefinedAction");
    
  }

  /**
   * setup a group from an audit
   */
  private void setupGroup() {
    String groupIdName = "groupId";
    AuditTypeBuiltin theAuditTypeBuiltin = this.getAuditTypeBuiltin();
    if (theAuditTypeBuiltin == AuditTypeBuiltin.GROUP_ADD 
        || theAuditTypeBuiltin == AuditTypeBuiltin.GROUP_DISABLE
        || theAuditTypeBuiltin == AuditTypeBuiltin.GROUP_ENABLE
        || theAuditTypeBuiltin == AuditTypeBuiltin.GROUP_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.GROUP_UPDATE) {
      groupIdName = "id";
    }
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_GROUP_ADD 
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_GROUP_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_GROUP_UPDATE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_ANYMSHIP_ADD
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_ANYMSHIP_UPDATE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_ANYMSHIP_DELETE) {
      groupIdName = "ownerGroupId";
    }
    if (theAuditTypeBuiltin == AuditTypeBuiltin.GROUP_COMPOSITE_ADD 
        || theAuditTypeBuiltin == AuditTypeBuiltin.GROUP_COMPOSITE_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.GROUP_COMPOSITE_UPDATE) {
      groupIdName = "ownerId";
    }
    if (theAuditTypeBuiltin == AuditTypeBuiltin.GROUP_COPY) {
      groupIdName = "oldGroupId";
    }
    String groupId = this.auditEntry.retrieveStringValue(groupIdName);
    Group group = GroupFinder.findByUuid(GrouperSession.staticGrouperSession(), groupId, false);
    GuiGroup guiGroup = new GuiGroup(group);
    this.setGuiGroup(guiGroup);
    
    if (group == null) {
      // set pit group if we're root
      boolean isWheelOrRoot = PrivilegeHelper.isWheelOrRoot(GrouperSession.staticGrouperSession().getSubject());
      if (isWheelOrRoot) {
        Set<PITGroup> pitGroups = GrouperDAOFactory.getFactory().getPITGroup().findBySourceId(groupId, false);
        if (pitGroups.size() > 0) {
          this.setGuiPITGroup(new GuiPITGroup(pitGroups.iterator().next()));
        }
      }
    }
  }

  /**
   * setup an attribute def from an audit
   */
  private void setupAttributeDef() {
    String attributeDefIdName = "attributeDefId";
    AuditTypeBuiltin theAuditTypeBuiltin = this.getAuditTypeBuiltin();
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_DEF_ADD 
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_DEF_UPDATE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_DEF_DELETE) {
      attributeDefIdName = "id";
    }
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_ATTRDEF_ADD 
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_ATTRDEF_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_ATTRDEF_UPDATE) {
      attributeDefIdName = "ownerAttributeDefId";
    }

    String attributeDefId = this.auditEntry.retrieveStringValue(attributeDefIdName);
    AttributeDef attributeDef = AttributeDefFinder.findById(attributeDefId, false);
    GuiAttributeDef guiAttributeDef = new GuiAttributeDef(attributeDef);
    this.setGuiAttributeDef(guiAttributeDef);
    
  }

  /**
   * setup a group from an audit
   */
  private void setupAttributeDefName() {
    String attributeDefNameIdName = "attributeDefNameId";
    AuditTypeBuiltin theAuditTypeBuiltin = this.getAuditTypeBuiltin();
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_DEF_NAME_ADD 
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_DEF_NAME_UPDATE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_DEF_NAME_DELETE) {
      attributeDefNameIdName = "id";
    }
    
    String attributeDefNameId = this.auditEntry.retrieveStringValue(attributeDefNameIdName);
    AttributeDefName attributeDefName = AttributeDefNameFinder.findById(attributeDefNameId, false);
    if (attributeDefName != null) {
      GuiAttributeDefName theGuiAttributeDefName = new GuiAttributeDefName(attributeDefName);
      this.setGuiAttributeDefName(theGuiAttributeDefName);
    }    
  }
  
  /**
   * setup a group from an audit
   */
  private void setupAttributeValue() {
    AuditTypeBuiltin theAuditTypeBuiltin = this.getAuditTypeBuiltin();
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_VALUE_ADD 
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_VALUE_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_VALUE_UPDATE) {
      // the row was selected by its group / folder / subject, which says nothing about the attribute:
      // only show the stored value if the user can read the attribute definition (ATTR_READ)
      if (this.isAttributeValueReadable()) {
        this.attributeValue = GrouperUtil.xmlEscape(GrouperUtil.abbreviate(this.auditEntry.retrieveStringValue("value"), 100));
      }
    }
  }

  /**
   * setup a member from an audit
   */
  private void setupMember() {
    
    String memberIdName = "memberId";
    AuditTypeBuiltin theAuditTypeBuiltin = this.getAuditTypeBuiltin();
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_IMMMSHIP_ADD || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_IMMMSHIP_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_IMMMSHIP_UPDATE) {
      memberIdName = "ownerMemberId";
    }
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_ANYMSHIP_ADD || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_ANYMSHIP_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_ANYMSHIP_UPDATE) {
      memberIdName = "ownerMemberId";
    }
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_MEMBER_ADD 
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_MEMBER_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_MEMBER_UPDATE) {
      memberIdName = "ownerMemberId";
    }
    String memberId = this.auditEntry.retrieveStringValue(memberIdName);
    Member member = MemberFinder.findByUuid(GrouperSession.staticGrouperSession(), memberId, false);
    GuiMember guiMember = new GuiMember(member);
    this.setGuiMember(guiMember);
  }
  
  /**
   * 
   */
  public void internal_setupMember() {
    setupMember();
  }
  
  /**
   * 
   */
  public void internal_setupGroup() {
    setupGroup();
  }
  
  /**
   * setup privilege
   */
  private void setupPrivilege() {

    String privilegeNameLabel = "privilegeName";
    
    String privilegeName = this.auditEntry.retrieveStringValue(privilegeNameLabel);
    
    Privilege privilege = Privilege.getInstance(privilegeName);
    
    GuiPrivilege guiPrivilege = new GuiPrivilege(privilege);
    
    this.setGuiPrivilege(guiPrivilege);
    
  }
  
  /**
   * user looking at the audit: the subject of the static session the audit screen runs in (the same
   * session the group / attribute lookups in this class are secured by)
   * @return the subject or null if there is no session
   */
  private static Subject auditViewerSubject() {
    GrouperSession grouperSession = GrouperSession.staticGrouperSession(false);
    return grouperSession == null ? null : grouperSession.getSubject();
  }

  /**
   * setup a group from an audit
   */
  private void setupStem() {
    String stemIdName = "stemId";
    AuditTypeBuiltin theAuditTypeBuiltin = this.getAuditTypeBuiltin();
    if (theAuditTypeBuiltin == AuditTypeBuiltin.STEM_ADD || theAuditTypeBuiltin == AuditTypeBuiltin.STEM_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.STEM_UPDATE) {
      stemIdName = "id";
    }
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_STEM_ADD || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_STEM_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ATTRIBUTE_ASSIGN_STEM_UPDATE) {
      stemIdName = "ownerStemId";
    }
    if (theAuditTypeBuiltin == AuditTypeBuiltin.STEM_COPY) {
      stemIdName = "oldStemId";
    }
    String stemId = this.auditEntry.retrieveStringValue(stemIdName);
    Stem stem = StemFinder.findByUuid(GrouperSession.staticGrouperSession(), stemId, false);
    // StemFinder.findByUuid is a lookup, not an authorization check.  Only show the live folder (name,
    // description, link) if the user looking at the audit can currently see it; otherwise render it
    // like a deleted folder, e.g. My Activity after the user's folder privileges were revoked
    if (stem != null && !StemViewAuthorization.canView(auditViewerSubject(), stem)) {
      stem = null;
    }
    GuiStem guiStem = new GuiStem(stem);
    this.setGuiStem(guiStem);
    
  }

  /**
   * setup a entity from an audit
   */
  private void setupEntity() {
    String entityIdName = "entityId";
    AuditTypeBuiltin theAuditTypeBuiltin = this.getAuditTypeBuiltin();
    if (theAuditTypeBuiltin == AuditTypeBuiltin.ENTITY_ADD 
        || theAuditTypeBuiltin == AuditTypeBuiltin.ENTITY_DELETE
        || theAuditTypeBuiltin == AuditTypeBuiltin.ENTITY_UPDATE) {
      entityIdName = "id";
    }
    String entityId = this.auditEntry.retrieveStringValue(entityIdName);
    Entity entity = new EntityFinder().addId(entityId).findEntity(false);
    GuiEntity guiEntity = new GuiEntity(entity);
    this.setGuiEntity(guiEntity);
    
  }
  
  private void setupAction() {
    String action = this.auditEntry.retrieveStringValue("action");
    this.action = action;
  }
  
  private void setupExportProperties() {
  	int exportSize = Integer.valueOf(this.auditEntry.retrieveStringValue("exportSize"));
  	String file = this.auditEntry.retrieveStringValue("file");
  	this.file = file;
  	this.exportSize = exportSize;
  }
  
  public int getExportSize() {
    return exportSize;
  }
  
  /**
   * file name for import and export, HTML escaped since the audits_* text templates print it
   * into the audit line as markup and the import file name comes from the uploading browser
   * @return the escaped file name
   */
  public String getFile() {
    return GrouperUtil.xmlEscape(file);
 }

  private void setupImportProperties() {
	  int added = Integer.valueOf(this.auditEntry.retrieveStringValue("totalAdded"));
	  int deleted = Integer.valueOf(this.auditEntry.retrieveStringValue("totalDeleted"));
	  String file = this.auditEntry.retrieveStringValue("file");
	  this.importTotalAdded = added;
	  this.importTotalDeleted = deleted;
	  this.file = file;
  }
  
  public int getImportTotalAdded() {
  	return importTotalAdded;
  }


  public int getImportTotalDeleted() {
	  return importTotalDeleted;
  }

  /**
   * @return link if available otherwise name
   */
  public String getGroupLinkOrName() {
    Group group = this.guiGroup != null ? this.guiGroup.getGroup() : null;
    PITGroup pitGroup = this.guiPITGroup != null ? this.guiPITGroup.getPITGroup() : null;
    
    if (group == null && pitGroup != null) {
      // html escape, the other branch returns a link built with escaped text
      return GrouperUtil.xmlEscape(pitGroup.getName());
    }
    
    // this includes if the group is actually null - will show as unknown in the UI
    if (this.guiGroup != null) {
      return this.guiGroup.getLink();
    }
    
    return null;
  }
}
