package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.Worker

internal object CrewWorkerEntry {
    private val spaces=Regex("[\\p{Z}\\s]+")
    fun clean(value:String)=value.replace(spaces," ").trim()

    // With no employer, a unique name can be reused; an ambiguous name must be picked explicitly.
    fun matches(workers:Iterable<Worker>,name:String,employer:String):List<Worker> =
        workers.filter{clean(it.name).equals(name,ignoreCase=true) &&
            (employer.isBlank() || clean(it.employer).equals(employer,ignoreCase=true))}
}
