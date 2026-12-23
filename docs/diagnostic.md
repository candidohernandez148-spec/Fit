# Diagnostic milestone
Observed: both CCCDs enabled in nRF Connect at 11:18 and 11:30; FC21 reported a one-byte 00 at 11:16 and 11:26. No payload shown and MTU not confirmed. The local SERVER examples are not remote services.
The new app scans by name (case insensitive), verifies both characteristic properties, requests MTU 512 and subscribes sequentially. It does not assume successful readback of CCCD. It logs raw packets locally, without assigning medical semantics. No proprietary command transmission, OTA or server dependency.
Test: disconnect nRF Connect and stop Fere Fit, install debug APK from Actions, grant permissions, connect, copy log. Confirm actual MTU, both CCCD statuses and any RX. If there is no RX, capture original application initialization on owned hardware. Do not publish private logs or MAC addresses.
Build and hardware verification remain required.
