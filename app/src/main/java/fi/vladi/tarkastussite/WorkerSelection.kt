package fi.vladi.tarkastussite

/** Retain the former single assignment even when reading an older backup. */
internal fun assignmentIds(primary:String?,additional:List<String>):Set<String> =
    (listOfNotNull(primary)+additional).toSet()
