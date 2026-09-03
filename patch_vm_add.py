import re

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'r') as f:
    content = f.read()

add_listing_old = """    fun addListing(listing: PropertyListing) {
        viewModelScope.launch {
            repository.insertListing(listing)
        }
    }"""
add_listing_new = """    fun addListing(listing: PropertyListing, uris: List<android.net.Uri>, context: android.content.Context, onComplete: () -> Unit) {
        viewModelScope.launch {
            if (uris.isEmpty()) {
                repository.insertListing(listing)
                onComplete()
                return@launch
            }
            val storageRef = com.google.firebase.storage.FirebaseStorage.getInstance().reference
            val uploadedUrls = mutableListOf<String>()
            for (uri in uris) {
                val fileRef = storageRef.child("properties/${java.util.UUID.randomUUID()}")
                try {
                    fileRef.putFile(uri).kotlinx.coroutines.tasks.await()
                    val downloadUrl = fileRef.downloadUrl.kotlinx.coroutines.tasks.await()
                    uploadedUrls.add(downloadUrl.toString())
                } catch (e: Exception) {
                    android.util.Log.e("Upload", "Failed to upload image", e)
                }
            }
            val updatedListing = listing.copy(
                imageUrl = uploadedUrls.firstOrNull() ?: "",
                imageUrls = uploadedUrls.joinToString(",")
            )
            repository.insertListing(updatedListing)
            onComplete()
        }
    }"""
content = content.replace(add_listing_old, add_listing_new)

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'w') as f:
    f.write(content)
