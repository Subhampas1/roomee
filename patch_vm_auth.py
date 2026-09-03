import re

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'r') as f:
    content = f.read()

auth_import = "import com.google.firebase.auth.FirebaseAuth\nimport com.google.firebase.auth.GoogleAuthProvider\nimport android.widget.Toast\n"
content = content.replace("import android.app.Application\n", auth_import + "import android.app.Application\n")

login_old = """    fun login(email: String) {
        _currentUserEmail.value = email
    }"""
login_new = """    fun loginWithGoogleToken(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        FirebaseAuth.getInstance().signInWithCredential(credential)
            .addOnSuccessListener { result ->
                _currentUserEmail.value = result.user?.email
            }
            .addOnFailureListener { e ->
                Toast.makeText(getApplication(), "Login failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }
    
    fun login(email: String) {
        // Quick preview login logic (fake sign-in)
        _currentUserEmail.value = email
    }"""
content = content.replace(login_old, login_new)

init_old = "init {}"
init_new = """init {
        // Check if user is already signed in
        val user = FirebaseAuth.getInstance().currentUser
        if (user != null) {
            _currentUserEmail.value = user.email
        }
    }"""
content = content.replace(init_old, init_new)

logout_old = """    fun logout() {
        _currentUserEmail.value = null
        _userRole.value = null
    }"""
logout_new = """    fun logout() {
        FirebaseAuth.getInstance().signOut()
        _currentUserEmail.value = null
        _userRole.value = null
    }"""
content = content.replace(logout_old, logout_new)

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'w') as f:
    f.write(content)
