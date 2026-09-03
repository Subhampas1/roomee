import re

with open('/app/applet/app/src/main/java/com/example/ui/components/AuthBottomSheet.kt', 'r') as f:
    content = f.read()

content = content.replace('viewModel.login(credential.id)', 'viewModel.loginWithGoogleToken(credential.idToken)')

with open('/app/applet/app/src/main/java/com/example/ui/components/AuthBottomSheet.kt', 'w') as f:
    f.write(content)
