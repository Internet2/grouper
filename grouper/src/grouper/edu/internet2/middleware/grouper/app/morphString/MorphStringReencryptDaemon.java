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
package edu.internet2.middleware.grouper.app.morphString;

import org.quartz.DisallowConcurrentExecution;

import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderStatus;
import edu.internet2.middleware.grouper.app.loader.OtherJobBase;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;

/**
 * OTHER_JOB_morphStringReencrypt: re-encrypts stored values with the morphString key which encrypts now, daily
 * (see {@link MorphStringReencrypt}).  Ends in error if some values could not be converted
 */
@DisallowConcurrentExecution
public class MorphStringReencryptDaemon extends OtherJobBase {

  /**
   * @see edu.internet2.middleware.grouper.app.loader.OtherJobBase#run(edu.internet2.middleware.grouper.app.loader.OtherJobBase.OtherJobInput)
   */
  @Override
  public OtherJobOutput run(OtherJobInput otherJobInput) {
    // e.g. OTHER_JOB_morphStringReencrypt
    String configName = GrouperClientUtils.stripPrefix(otherJobInput.getJobName(), "OTHER_JOB_");
    boolean dryRun = GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("otherJob." + configName + ".dryRun", false);

    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt().assignDryRun(dryRun);
    String report = morphStringReencrypt.reencrypt();

    // the daemon logs screen shows the job message, not the job description
    otherJobInput.getHib3GrouperLoaderLog().setJobMessage(report);
    otherJobInput.getHib3GrouperLoaderLog().setUpdateCount(morphStringReencrypt.count("convertedFromOriginal")
        + morphStringReencrypt.count("convertedFromOldKey") + morphStringReencrypt.count("fileValuesMoved"));
    if (morphStringReencrypt.hasProblems()) {
      otherJobInput.getHib3GrouperLoaderLog().setStatus(GrouperLoaderStatus.ERROR.name());
    }
    return null;
  }

}
