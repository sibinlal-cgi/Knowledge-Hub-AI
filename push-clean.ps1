<#
  push-clean.ps1
  Usage: run this from repo root (where .gitignore and onboarding-backend are)
    cd C:\Users\ishana.pujara\IdeaProjects\Marv1n-AI-fresh
    .\push-clean.ps1
#>

Set-StrictMode -Version Latest

# ---- Config ----
$remoteUrl = 'https://github.com/sweatha-v/Marv1n-AI.git'
$branchName = 'chatbot-v1'

# paths to untrack (adjust if needed)
$pathsToUntrack = @(
  'onboarding-backend/build/',
  'onboarding-backend/.gradle/',
  '.idea/',
  'onboarding-backend/truststore/',
  'mytruststore.jks'
)

try {
    Write-Host "Repository root: $(Get-Location)" -ForegroundColor Cyan

    # Ensure remote exists or set it
    $remoteList = git remote 2>$null
    if ($LASTEXITCODE -ne 0) {
        throw "This folder is not a git repo or git is not available in PATH."
    }

    if ($remoteList -contains 'origin') {
        git remote set-url origin $remoteUrl
        Write-Host "Updated origin URL to $remoteUrl"
    } else {
        git remote add origin $remoteUrl
        Write-Host "Added origin remote $remoteUrl"
    }

    # Fetch origin and show branches
    git fetch origin --prune
    Write-Host "Fetched origin."

    # Checkout or create branch
    $existsRemotely = (git ls-remote --heads origin $branchName) -ne $null
    $localBranches = git branch --list $branchName
    if ($localBranches) {
        git checkout $branchName
        Write-Host "Checked out existing local branch $branchName"
    } elseif ($existsRemotely) {
        git checkout --track origin/$branchName
        Write-Host "Checked out remote branch origin/$branchName"
    } else {
        git checkout -b $branchName
        Write-Host "Created and switched to new branch $branchName"
    }

    # Ensure .gitignore is staged
    if (Test-Path '.gitignore') {
        git add .gitignore
    } else {
        Write-Warning ".gitignore not found at repo root. Make sure it's in place."
    }

    # Untrack unwanted paths (safe: doesn't delete files from disk)
    foreach ($p in $pathsToUntrack) {
        Write-Host "Attempting to untrack: $p"
        git rm -r --cached $p 2>$null
    }

    # Stage everything
    git add .

    # Show staged changes
    $staged = git diff --cached --name-only
    if (-not $staged) {
        Write-Host "No changes staged for commit. Nothing to commit." -ForegroundColor Yellow
    } else {
        Write-Host "Files staged for commit:" -ForegroundColor Green
        $staged | ForEach-Object { Write-Host "  $_" }

        # Commit
        $commitMessage = "Cleanup: add .gitignore; remove build/IDE/truststore artifacts from tracking"
        git commit -m $commitMessage
        Write-Host "Committed: $commitMessage" -ForegroundColor Green
    }

    # Push to remote branch (non-forcing)
    Write-Host "Pushing to origin/$branchName ..."
    $pushResult = git push origin $branchName 2>&1
    Write-Host $pushResult

    if ($LASTEXITCODE -eq 0) {
        Write-Host "Push successful to origin/$branchName" -ForegroundColor Green
    } else {
        Write-Warning "Push returned non-zero exit code. If it's a remote-rejected error, you may need to force-push or open a PR."
        Write-Host "If you really want to overwrite remote branch, run: git push origin $branchName --force" -ForegroundColor Yellow
    }

    Write-Host "Done."
}
catch {
    Write-Error "Error: $_"
}
