package org.fit.rewrite

/** Session-scoped delivery hook; no notification access or background collection. */
object PhoneAlerts { var deliver: ((Int,String)->Boolean)? = null }
