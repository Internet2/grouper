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

import org.quartz.DisallowConcurrentExecution;

import edu.internet2.middleware.grouper.app.loader.OtherJobBase;

/**
 * GRP-7652: daemon which rotates the OAuth access token signing key, see
 * {@link GrouperOAuthSigningKeyRotate}.  Runs daily; it only creates a key when one is due, so the
 * rotation period is grouper.oauth.signingKey.rotateEveryDays, not the cron.  Does nothing until OAuth
 * access tokens have been issued (the first key is created on first use).
 * <pre>
 * otherJob.oauthSigningKeyRotateDaemon.class = edu.internet2.middleware.grouper.authentication.GrouperOAuthSigningKeyRotateDaemon
 * otherJob.oauthSigningKeyRotateDaemon.quartzCron = 0 37 3 * * ?
 * </pre>
 */
@DisallowConcurrentExecution
public class GrouperOAuthSigningKeyRotateDaemon extends OtherJobBase {

  @Override
  public OtherJobOutput run(OtherJobInput otherJobInput) {

    GrouperOAuthSigningKeyRotateResult result = new GrouperOAuthSigningKeyRotate().execute();

    otherJobInput.getHib3GrouperLoaderLog().setJobMessage(result.toString());
    otherJobInput.getHib3GrouperLoaderLog().setInsertCount(result.getCreatedKid() == null ? 0 : 1);
    otherJobInput.getHib3GrouperLoaderLog().setDeleteCount(result.getRemovedKids().size());

    return null;
  }

}
