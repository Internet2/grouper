/**
 * Copyright 2014 Internet2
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
/*
 * @author mchyzer
 * $Id: GrouperReportTest.java,v 1.3 2009-03-20 19:56:42 mchyzer Exp $
 */
package edu.internet2.middleware.grouper.misc;

import java.sql.Timestamp;

import edu.internet2.middleware.grouper.app.loader.GrouperLoaderStatus;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderType;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.helper.GrouperTest;


/**
 *
 */
public class GrouperReportTest extends GrouperTest {

  /**
   * @param name
   */
  public GrouperReportTest(String name) {
    super(name);
  }

  /**
   * test the report
   */
  public void testReport() {
    @SuppressWarnings("unused")
    String report = GrouperReport.report();
  }

  /**
   * the report has the job message of a daemon which ended in error
   */
  public void testReportHasErrorJobMessage() {
    Timestamp now = new Timestamp(System.currentTimeMillis());
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = new Hib3GrouperLoaderLog();
    hib3GrouperLoaderLog.setJobName("OTHER_JOB_junitGrouperReportTest");
    hib3GrouperLoaderLog.setJobType(GrouperLoaderType.OTHER_JOB.name());
    hib3GrouperLoaderLog.setStatus(GrouperLoaderStatus.ERROR.name());
    hib3GrouperLoaderLog.setStartedTime(now);
    hib3GrouperLoaderLog.setEndedTime(now);
    hib3GrouperLoaderLog.setMillis(1);
    hib3GrouperLoaderLog.setUnresolvableSubjectCount(0);
    hib3GrouperLoaderLog.setJobMessage("junit reason the job failed");
    hib3GrouperLoaderLog.store();

    String report = GrouperReport.report();
    assertTrue(report, report.contains("OTHER_JOB_junitGrouperReportTest"));
    assertTrue(report, report.contains("error:             junit reason the job failed"));
  }
  
}
