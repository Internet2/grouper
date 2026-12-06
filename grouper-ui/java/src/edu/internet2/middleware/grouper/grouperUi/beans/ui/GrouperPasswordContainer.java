package edu.internet2.middleware.grouper.grouperUi.beans.ui;

import java.util.ArrayList;
import java.util.List;

import edu.internet2.middleware.grouper.authentication.GrouperPassword.EncryptionType;
import edu.internet2.middleware.grouper.authentication.GrouperSelfServiceJwtKeys;

public class GrouperPasswordContainer {
  
  /**
   * gui grouper password user is currently viewing/editing/adding
   */
  private GuiGrouperPassword guiGrouperPassword;
  
  
  private String privateKey;
  
  
  public String getPrivateKey() {
    return privateKey;
  }


  
  public void setPrivateKey(String privateKey) {
    this.privateKey = privateKey;
  }


  public GuiGrouperPassword getGuiGrouperPassword() {
    return guiGrouperPassword;
  }

  
  public void setGuiGrouperPassword(GuiGrouperPassword guiGrouperPassword) {
    this.guiGrouperPassword = guiGrouperPassword;
  }

  /**
   * public key types the UI can generate, for the key type dropdown
   * @return enum names, e.g. RS_3072, EC_P256
   */
  public List<String> getKeyTypes() {
    List<String> result = new ArrayList<String>();
    for (EncryptionType encryptionType : EncryptionType.values()) {
      if (encryptionType.isPublicKey()) {
        result.add(encryptionType.name());
      }
    }
    return result;
  }

  /**
   * @return enum name of the key type selected by default (grouper.selfService.jwt.defaultKeyType)
   */
  public String getDefaultKeyType() {
    return GrouperSelfServiceJwtKeys.defaultKeyType().name();
  }

}
