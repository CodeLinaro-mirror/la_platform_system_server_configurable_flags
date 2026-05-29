/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.tests.flags;

import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.testtype.DeviceJUnit4ClassRunner;
import com.android.tradefed.testtype.junit4.BaseHostJUnit4Test;
import com.android.tradefed.util.RunUtil;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(DeviceJUnit4ClassRunner.class)
public class FlagsHealthCheckHostTest extends BaseHostJUnit4Test {
    private ITestDevice mDevice;

    @Before
    public void setUp() throws Exception {
        mDevice = getDevice();
        mDevice.enableAdbRoot();
        // Clean up state before test
        mDevice.executeShellCommand("setprop persist.device_config.attempted_boot_count 0");
        mDevice.executeShellCommand("setprop sys.init.updatable_crashing 0");
        mDevice.executeShellCommand("rm -f /data/server_configurable_flags/reset_flags");
        mDevice.executeShellCommand("setprop device_config.reset_performed false");
        // Remove our test flag if it exists
        mDevice.executeShellCommand("setprop persist.device_config.connectivity.test_flag \"\"");
    }

    @After
    public void tearDown() throws Exception {
        // Clean up state after test
        mDevice.executeShellCommand("setprop persist.device_config.attempted_boot_count 0");
        mDevice.executeShellCommand("setprop sys.init.updatable_crashing 0");
        mDevice.executeShellCommand("rm -f /data/server_configurable_flags/reset_flags");
        mDevice.executeShellCommand("setprop device_config.reset_performed false");
        mDevice.executeShellCommand("setprop persist.device_config.connectivity.test_flag \"\"");
    }

    @Test
    public void testBootFailureThresholdTriggersReset() throws Exception {
        // 1. Set a dummy flag in a namespace flags_health_check is allowed to reset
        mDevice.executeShellCommand("setprop persist.device_config.connectivity.test_flag true");
        // Verify it is set
        assertEquals(
                "true",
                mDevice.executeShellCommand(
                                "getprop persist.device_config.connectivity.test_flag")
                        .trim());

        // 2. Simulate boot failures
        // The threshold is 4. We set it to 4, so the next reboot will trigger the reset.
        mDevice.executeShellCommand("setprop persist.device_config.attempted_boot_count 4");

        // Reboot the device
        mDevice.reboot();

        // After reboot, verify that the flag is reset (value should be empty)
        String flagValue =
                mDevice.executeShellCommand(
                                "getprop persist.device_config.connectivity.test_flag")
                        .trim();
        assertEquals("", flagValue);

        // Verify reset_performed is true
        String resetPerformed =
                mDevice.executeShellCommand("getprop device_config.reset_performed")
                        .trim();
        assertEquals("true", resetPerformed);

        // Verify the file exists and contains our flag
        String fileContent =
                mDevice.executeShellCommand("cat /data/server_configurable_flags/reset_flags")
                        .trim();
        assertTrue(fileContent.contains("persist.device_config.connectivity.test_flag"));
    }

    @Test
    public void testUpdatableCrashingTriggersReset() throws Exception {
        // 1. Set a dummy flag in a namespace flags_health_check is allowed to reset
        mDevice.executeShellCommand("setprop persist.device_config.connectivity.test_flag true");
        assertEquals(
                "true",
                mDevice.executeShellCommand(
                                "getprop persist.device_config.connectivity.test_flag")
                        .trim());

        // 2. Trigger updatable crashing
        mDevice.executeShellCommand("setprop sys.init.updatable_crashing 1");

        // It runs asynchronously via init. We poll for the reset.
        boolean resetDone = false;
        for (int i = 0; i < 10; i++) {
            RunUtil.getDefault().sleep(1000);
            String resetPerformed =
                    mDevice.executeShellCommand("getprop device_config.reset_performed")
                            .trim();
            if ("true".equals(resetPerformed)) {
                resetDone = true;
                break;
            }
        }
        assertTrue("Flag reset was not performed", resetDone);

        // Verify that the flag is reset
        String flagValue =
                mDevice.executeShellCommand(
                                "getprop persist.device_config.connectivity.test_flag")
                        .trim();
        assertEquals("", flagValue);

        // Verify the file exists and contains our flag
        String fileContent =
                mDevice.executeShellCommand("cat /data/server_configurable_flags/reset_flags")
                        .trim();
        assertTrue(fileContent.contains("persist.device_config.connectivity.test_flag"));
    }
}
