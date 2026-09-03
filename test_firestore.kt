import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore

fun test() {
    val db = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), "roomee")
}
