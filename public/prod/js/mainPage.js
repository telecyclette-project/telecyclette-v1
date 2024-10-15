window.onload = init

function init() {
    // the code to be called when the dom has loaded
    // #document has its nodes
    const deleteDialog = document.getElementById("deleteDialog")
    const btn = document.getElementById("dialogBtn")
    const dialogInput = document.getElementById("dialogInput")
    console.log('tutto', deleteDialog, btn)
    btn.addEventListener("click", (userid) => {
        console.log('eccomi')
        console.log('Check version -------------------------------------')
        deleteDialog.showModal()
        let labelText = `Do you want to permanently delete user: ${userid}`
        document.getElementById("deleteLbl").innerText = labelText
    })
}

function openDlg(userid) {
    console.log('eccomi')
    deleteDialog.showModal()
    let labelText = `Do you want to permanently delete user: ${userid}`
    document.getElementById("deleteLbl").innerText = labelText
    dialogInput.value = userid
}