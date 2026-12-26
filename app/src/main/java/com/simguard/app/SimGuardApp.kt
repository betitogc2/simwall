package com.simguard.app

import android.app.Application
import com.simguard.app.data.SimGuardRepository
import com.simguard.app.telecom.CallLogLookupHelper
import com.simguard.app.telecom.CallStateCoordinator
import com.simguard.app.telecom.ContactsLookupHelper
import com.simguard.app.telecom.SimInspector

class SimGuardApp : Application() {

    lateinit var repository: SimGuardRepository
        private set

    lateinit var simInspector: SimInspector
        private set

    lateinit var contactsLookupHelper: ContactsLookupHelper
        private set

    lateinit var callLogLookupHelper: CallLogLookupHelper
        private set

    lateinit var callStateCoordinator: CallStateCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        repository = SimGuardRepository(this)
        simInspector = SimInspector(this)
        contactsLookupHelper = ContactsLookupHelper(this)
        callLogLookupHelper = CallLogLookupHelper(this)
        callStateCoordinator = CallStateCoordinator(this)
    }
}
