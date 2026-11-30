/*******************************************************************************
 * Copyright 2012 Internet2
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
package edu.internet2.middleware.grouper.ui.tags;

import junit.framework.Test;
import junit.framework.TestSuite;

public class AllUiTagsTests {

	public static Test suite() {
		TestSuite suite = new TestSuite(
				"Test for edu.internet2.middleware.grouper.ui.tags");
		//$JUnit-BEGIN$
		suite.addTestSuite(GrouperMessageTagTest.class);
		suite.addTestSuite(GrouperUiFunctionsTest.class);
		//$JUnit-END$
    suite.addTestSuite(GrouperComboboxTag2XssTest.class);
    suite.addTestSuite(GrouperUiFunctionsSubjectLabelEscapingTest.class);
		return suite;
	}

}
