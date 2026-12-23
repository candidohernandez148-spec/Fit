package org.fit.rewrite

/** Main-thread session hooks; inactive by default and cleared when the activity closes. */
object PhoneAlerts { var deliver: ((Int,String)->Boolean)? = null; var allowed: ((String)->Boolean)? = null }
