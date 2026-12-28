package edu.internet2.middleware.grouper.app.emma;

import org.apache.commons.lang3.StringUtils;

/**
 * What the Emma provisioner does in Emma when Grouper deletes an entity
 * (provisioner.&lt;configId&gt;.emmaDeleteEntityStrategy)
 */
public enum EmmaDeleteEntityStrategy {

  /**
   * archive the member (DELETE /members/{id}).  The member goes to Archived Items in Emma and is
   * not listed anymore.  This is the default
   */
  archive,

  /**
   * opt out the member (PUT /members/{id} with status_to o).  The member stays in Emma and in its
   * groups but gets no more mailings.  Note: opted out members are still listed, so if Grouper keeps
   * deleting them (e.g. deleteEntitiesIfNotExistInGrouper) the opt out is skipped if already opted out.
   * Note: Grouper never opts a member back in, since it could be the person who unsubscribed.  If the person comes
   * back in Grouper they are added to the Emma groups and a warning is logged, but someone needs to opt them in in Emma
   */
  optOut,

  /**
   * permanently delete the member (POST /members/purge), e.g. for GDPR erasure.  Cannot be undone
   */
  purge;

  /**
   * convert a string to the enum, case insensitive
   * @param string
   * @return the enum or null if blank
   */
  public static EmmaDeleteEntityStrategy valueOfIgnoreCase(String string) {
    if (StringUtils.isBlank(string)) {
      return null;
    }
    for (EmmaDeleteEntityStrategy emmaDeleteEntityStrategy : EmmaDeleteEntityStrategy.values()) {
      if (StringUtils.equalsIgnoreCase(string, emmaDeleteEntityStrategy.name())) {
        return emmaDeleteEntityStrategy;
      }
    }
    throw new RuntimeException("Invalid emmaDeleteEntityStrategy: '" + string + "', expecting one of: archive, optOut, purge");
  }
}
